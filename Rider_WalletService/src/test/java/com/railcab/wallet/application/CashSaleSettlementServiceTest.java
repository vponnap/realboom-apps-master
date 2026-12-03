package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PendingCashSale;
import com.railcab.wallet.domain.model.SettlementStatus;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CASH sales settle when the company's part of the driver's cash has reached it (dues recovered), oldest first. */
class CashSaleSettlementServiceTest {

    private static final String TENANT = "t1";
    private static final String APP = "BESTRIDE";
    private static final CallerIdentity SERVICE = new CallerIdentity("SERVICE:franchise", "SERVICE", List.of("SERVICE"), null,
            TENANT, true);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final IdempotencyService idempotency = new IdempotencyService();
    private final SchedulerLock lock = mock(SchedulerLock.class);
    private SaleUseCase sales;
    private CashSaleSettlementService cash;
    private int keys;

    @BeforeEach
    void setUp() {
        PostingService posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, idempotency, clock, mock(PlatformTransactionManager.class));
        sales = new SaleUseCase(posting, mock(AppPolicy.class), idempotency);
        WalletSettings settings = mock(WalletSettings.class);
        when(settings.schedulerLease()).thenReturn(Duration.ofMinutes(5));
        cash = new CashSaleSettlementService(ports.journals, ports.accounts, posting, idempotency, lock, settings);
    }

    private String key() {
        clock.advance(Duration.ofSeconds(1));
        return "k-" + (++keys);
    }

    private static WalletCommands.SaleShare share(WalletCommands.SharePartyType type, String id, String amount) {
        return new WalletCommands.SaleShare(null, type, id, new BigDecimal(amount));
    }

    /** A cash ride of 100: platform 10, agent 5, the driver keeps 85 (the company's 15 is owed by the driver). */
    private JournalView cashSale(String eventId, String driver) {
        return sales.sale(SERVICE, key(), "c", new WalletCommands.Sale(APP, "RIDE_COMPLETED", eventId, new BigDecimal("100.00"),
                WalletCommands.SaleSource.CASH, null, List.of(share(WalletCommands.SharePartyType.PLATFORM, null, "10.00"),
                share(WalletCommands.SharePartyType.AGENT, "agent-1", "5.00"),
                share(WalletCommands.SharePartyType.PROVIDER, driver, "85.00")), "RIDE_COMPLETED"));
    }

    /** A settled gateway ride paying the driver {@code driverShare}: their dues are recovered from it first. */
    private void paidGatewayRide(String eventId, String driver, String driverShare) {
        BigDecimal share = new BigDecimal(driverShare);
        sales.sale(SERVICE, key(), "c", new WalletCommands.Sale(APP, "RIDE_COMPLETED", eventId, share.add(BigDecimal.TEN),
                WalletCommands.SaleSource.GATEWAY, null, List.of(share(WalletCommands.SharePartyType.PLATFORM, null, "10.00"),
                share(WalletCommands.SharePartyType.PROVIDER, driver, driverShare)), "RIDE_COMPLETED"));
        sales.settle(SERVICE, key(), "c", eventId);
    }

    private SettlementStatus status(JournalView sale) {
        return ports.journals.settlementStatus(UUID.fromString(sale.journalId())).orElse(null);
    }

    private Money balance(AccountType type, String owner) {
        return ports.accounts.find(AccountKey.party(TENANT, type, owner)).map(Account::balance).orElse(Money.ZERO);
    }

    @Test
    void aCashSaleWaitsWhileTheDriverStillOwesTheCompanysPart() {
        JournalView sale = cashSale("cash-1", "drv-1");

        assertThat(cash.run()).isZero();

        assertThat(status(sale)).isEqualTo(SettlementStatus.PENDING);
        assertThat(balance(AccountType.AGENT_EARNINGS_PENDING, "agent-1")).isEqualTo(Money.of("5"));
    }

    @Test
    void onceTheDuesAreRecoveredTheCashSaleSettlesOnce() {
        JournalView sale = cashSale("cash-2", "drv-2");
        paidGatewayRide("gw-2", "drv-2", "40.00");
        assertThat(balance(AccountType.DRIVER_DUES, "drv-2")).isEqualTo(Money.ZERO);

        assertThat(cash.run()).isEqualTo(1);

        assertThat(status(sale)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).as("the agent's share is payable now").isEqualTo(Money.of("5"));
        assertThat(cash.run()).as("settled once").isZero();
    }

    @Test
    void aCashSaleCoveredByTheDriversEarningsSettlesAtOnce() {
        paidGatewayRide("gw-3", "drv-3", "50.00");
        JournalView sale = cashSale("cash-3", "drv-3");
        assertThat(balance(AccountType.DRIVER_DUES, "drv-3")).isEqualTo(Money.ZERO);

        cash.run();

        assertThat(status(sale)).isEqualTo(SettlementStatus.SETTLED);
    }

    @Test
    void partlyRecoveredDuesSettleTheOldestSalesFirst() {
        JournalView first = cashSale("cash-4a", "drv-4");
        JournalView second = cashSale("cash-4b", "drv-4");
        paidGatewayRide("gw-4", "drv-4", "20.00"); // recovers 20 of the 30 owed

        cash.run();

        assertThat(status(first)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(status(second)).isEqualTo(SettlementStatus.PENDING);
    }

    @Test
    void anotherInstanceHoldingTheLeaseMeansNothingRuns() {
        when(lock.tryAcquire(anyString(), anyLong())).thenReturn(false);
        cashSale("cash-5", "drv-5");
        paidGatewayRide("gw-5", "drv-5", "40.00");

        assertThat(cash.runScheduled()).isZero();
    }

    @Test
    void coveredCountsOutstandingDuesAgainstThePendingSalesFirst() {
        PendingCashSale a = new PendingCashSale(TENANT, UUID.randomUUID(), "a", "d", Money.of("10"), Instant.EPOCH);
        PendingCashSale b = new PendingCashSale(TENANT, UUID.randomUUID(), "b", "d", Money.ZERO, Instant.EPOCH);
        PendingCashSale c = new PendingCashSale(TENANT, UUID.randomUUID(), "c", "d", Money.of("10"), Instant.EPOCH);

        assertThat(CashSaleSettlementService.covered(List.of(a, b, c), Money.of("20"))).isEmpty();
        assertThat(CashSaleSettlementService.covered(List.of(a, b, c), Money.of("10"))).containsExactly(a, b);
        assertThat(CashSaleSettlementService.covered(List.of(b, a), Money.of("15"))).as("no dues: covered at once").containsExactly(b);
        assertThat(CashSaleSettlementService.covered(List.of(a, c), Money.ZERO)).containsExactly(a, c);
    }
}
