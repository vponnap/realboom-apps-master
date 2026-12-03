package com.railcab.wallet.application;

import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PendingCashSale;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Settles CASH sales once the driver's cash for the company has reached it (docs/FRANCHISE_PLAN.md step 8, decision D7).
 *
 * <p><b>The rule.</b> In a CASH sale the provider (driver) keeps the whole fare in cash. The company's part (platform, tax,
 * franchise, agent, referrer shares) is collected from the driver inside the same SALE journal: first from the driver's
 * DRIVER_EARNINGS (money the company already holds for them, so that part has reached the company at once), the rest is booked
 * to their DRIVER_DUES (owed). Dues come back when later earnings recover them (every provider credit recovers dues first) or
 * when staff record a cash payment of dues. There is no separate driver-to-company cash handover in the platform today (the
 * {@code /agent/cash-handovers} flow is for staff COLLECTOR_CASH, and Ride's {@code confirm-cash} is rider-to-driver).
 * So a CASH sale is <b>covered</b>, and settled, when the dues it charged have been recovered:
 * <ul>
 *   <li>per driver and organization, the PENDING cash sales are taken oldest first;</li>
 *   <li>{@code charged} = the dues those sales booked; {@code outstanding} = the driver's DRIVER_DUES balance now;
 *   {@code recovered = max(0, charged - outstanding)} (conservative: any dues still owed are counted against these sales first);</li>
 *   <li>sales are settled oldest first while their cumulative dues stay within {@code recovered}; a sale that charged no dues
 *   is covered at once; the first sale that is not covered stops that driver's run (first in, first out).</li>
 * </ul>
 * Settling uses the same SALE_SETTLEMENT as Payment's gateway capture ({@link PostingService#settleSale}), keyed
 * {@code sale-settle:<eventId>}, so it happens once. A driver who never pays their dues leaves the sale PENDING, and the daily
 * STALE_SETTLEMENT alert reports it. Runs under a lease, so one instance at a time.
 */
@Service
public class CashSaleSettlementService {

    private static final Logger log = LoggerFactory.getLogger(CashSaleSettlementService.class);

    private final JournalRepository journals;
    private final AccountRepository accounts;
    private final PostingService posting;
    private final IdempotencyService idempotency;
    private final SchedulerLock lock;
    private final WalletSettings walletSettings;

    public CashSaleSettlementService(JournalRepository journals, AccountRepository accounts, PostingService posting,
                                     IdempotencyService idempotency, SchedulerLock lock, WalletSettings walletSettings) {
        this.journals = journals;
        this.accounts = accounts;
        this.posting = posting;
        this.idempotency = idempotency;
        this.lock = lock;
        this.walletSettings = walletSettings;
    }

    /** @return how many sales were settled, or 0 when another instance holds the lease */
    public int runScheduled() {
        if (!lock.tryAcquire(WalletApplicationConstants.LOCK_CASH_SALE_SETTLEMENT, walletSettings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return run();
        } finally {
            lock.release(WalletApplicationConstants.LOCK_CASH_SALE_SETTLEMENT);
        }
    }

    /** One run over the oldest PENDING cash sales. Never throws for one sale. @return how many were settled */
    public int run() {
        Map<String, List<PendingCashSale>> byDriver = new LinkedHashMap<>();
        for (PendingCashSale sale : journals.pendingCashSales(WalletApplicationConstants.CASH_SALE_SETTLEMENT_BATCH)) {
            if (sale.providerUserId() != null) {
                byDriver.computeIfAbsent(sale.tenantId() + "\u0000" + sale.providerUserId(), k -> new ArrayList<>()).add(sale);
            }
        }
        int settled = 0;
        for (List<PendingCashSale> sales : byDriver.values()) {
            for (PendingCashSale sale : covered(sales, outstandingDues(sales.get(0)))) {
                if (settle(sale)) {
                    settled++;
                }
            }
        }
        if (settled > 0) {
            log.info("wallet.cash-sale-settlement settled={} drivers={}", settled, byDriver.size());
        }
        return settled;
    }

    /**
     * @param sales       one driver's PENDING cash sales, oldest first
     * @param outstanding the driver's DRIVER_DUES balance now
     * @return the oldest sales whose charged dues have been recovered (see the class rule)
     */
    static List<PendingCashSale> covered(List<PendingCashSale> sales, Money outstanding) {
        Money charged = sales.stream().map(PendingCashSale::duesCharged).reduce(Money.ZERO, Money::plus);
        Money owed = outstanding.isNegative() ? Money.ZERO : outstanding;
        Money recovered = charged.greaterThan(owed) ? charged.minus(owed) : Money.ZERO;
        List<PendingCashSale> covered = new ArrayList<>();
        Money used = Money.ZERO;
        for (PendingCashSale sale : sales) {
            Money next = used.plus(sale.duesCharged());
            if (next.greaterThan(recovered)) {
                break;
            }
            used = next;
            covered.add(sale);
        }
        return covered;
    }

    private Money outstandingDues(PendingCashSale sale) {
        return accounts.find(AccountKey.party(sale.tenantId(), AccountType.DRIVER_DUES, sale.providerUserId()))
                .map(Account::balance).orElse(Money.ZERO);
    }

    private boolean settle(PendingCashSale sale) {
        CommandContext ctx = CommandContext.system(sale.tenantId(), WalletApplicationConstants.SALE_SETTLE_KEY_PREFIX + sale.eventId(),
                idempotency.hash(JournalType.SALE_SETTLEMENT, sale.eventId()),
                WalletApplicationConstants.CASH_SETTLEMENT_CORRELATION_PREFIX + sale.eventId());
        try {
            Optional<JournalView> replay = posting.findReplay(ctx);
            JournalView settlement = replay.isPresent() ? replay.get() : posting.settleSale(ctx, sale.eventId());
            log.info("wallet.cash-sale-settlement.settled tenant={} event={} journal={}", sale.tenantId(), sale.eventId(),
                    settlement.journalId());
            return !settlement.replayed();
        } catch (WalletDomainException e) {
            log.warn("wallet.cash-sale-settlement.skipped tenant={} event={} code={}", sale.tenantId(), sale.eventId(), e.errorCode());
            return false;
        } catch (RuntimeException e) {
            log.error("wallet.cash-sale-settlement.failed tenant={} event={}", sale.tenantId(), sale.eventId(), e);
            return false;
        }
    }
}
