package com.railcab.wallet.application;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.common.money.MoneyConstants;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.domain.WalletDomainConstants;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.FundingSource;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.AllocationStatus;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Hold;
import com.railcab.wallet.domain.model.HoldStatus;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.LotAllocation;
import com.railcab.wallet.domain.model.LotSourceType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OutboxEvent;
import com.railcab.wallet.domain.model.SettlementStatus;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.HoldRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.LotRepository;
import com.railcab.wallet.domain.port.OutboxRepository;
import com.railcab.wallet.domain.service.AccountLockOrder;
import com.railcab.wallet.domain.service.LotAllocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static com.railcab.wallet.application.WalletApplicationConstants.*;

/**
 * The only writer of ledger entries. Every journal type of design section 6 is posted here, following the posting
 * algorithm of section 8.1:
 * <ol>
 * <li>idempotency: a stored journal with the same tenant, scope and key is replayed ({@code replayed=true}) when
 * the request hash matches and refused with IDEMPOTENCY_CONFLICT when it does not;</li>
 * <li>one short transaction: the affected accounts are locked ({@code SELECT ... FOR UPDATE}) party accounts first
 * and system accounts last, each by id ({@link AccountLockOrder}),
 * the key is checked again under the locks, balances and limits are checked, the journal and its entries are
 * inserted with balance-after, cached balances, lots, allocations and the per-app summary are updated, and the outbox
 * event is written;</li>
 * <li>a concurrent duplicate that slips past both checks hits the unique key; the loser re-reads and replays;</li>
 * <li>the wait for an account lock is bounded ({@code railcab.wallet.posting.lock-timeout}, applied by the account
 * adapter as a transaction-local Postgres {@code lock_timeout}); on expiry the transaction is rolled back and the
 * call fails with {@code BUSY} (409). It is never retried here: the caller retries with the same key.</li>
 * </ol>
 * No remote call is made while a transaction is open: callers do UAM lookups before calling in.
 */
@Service
public class PostingService {

    private static final Logger log = LoggerFactory.getLogger(PostingService.class);

    private final AccountRepository accounts;
    private final JournalRepository journals;
    private final LotRepository lots;
    private final HoldRepository holds;
    private final OutboxRepository outbox;
    private final IdempotencyService idempotency;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final LotAllocator allocator = new LotAllocator();

    public PostingService(AccountRepository accounts, JournalRepository journals, LotRepository lots,
                          HoldRepository holds, OutboxRepository outbox, IdempotencyService idempotency, Clock clock,
                          PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.journals = journals;
        this.lots = lots;
        this.holds = holds;
        this.outbox = outbox;
        this.idempotency = idempotency;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------ issuing journals

    /** AGENT_FLOAT_TOPUP: Dr SYS_ISSUANCE[app] / Cr AGENT_FLOAT. */
    public JournalView floatTopUp(CommandContext ctx, String agentUserId, String appCode, Money amount, String reason) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID issuance = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_ISSUANCE, appCode), now);
            UUID floatId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.AGENT_FLOAT, agentUserId), now);
            Ledger ledger = new Ledger(ctx, List.of(issuance, floatId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Account before = ledger.account(floatId);
            ledger.debit(issuance, amount, appCode).credit(floatId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.AGENT_FLOAT_TOPUP, appCode, agentUserId, null, null,
                    null, null, reason, adminMetadata(reason, before, before.balanceAfter(Direction.CREDIT, amount))));
            return JournalView.of(journal, false);
        });
    }

    /**
     * PARTNER_FLOAT_DEBIT / PARTNER_FLOAT_CREDIT / PARTNER_FLOAT_SETTLEMENT against a partner's (or franchise agent's) float. The
     * float is locked with the counter account, so the credit-limit floor is checked under the lock and concurrent debits can
     * never take the balance below minus the limit. {@code floatSide} DEBIT draws the float down, CREDIT builds it up.
     *
     * @throws WalletDomainException FLOAT_LIMIT_EXCEEDED when a debit would go below minus the credit limit, ACCOUNT_FROZEN
     */
    public JournalView partnerFloat(CommandContext ctx, JournalType type, String userId, String appCode,
                                    Direction floatSide, Money amount, String referenceType, String referenceId,
                                    String description) {
        if (!type.partnerFloat()) {
            throw new IllegalArgumentException("Not a partner float journal type: " + type);
        }
        AccountType counterType = type == JournalType.PARTNER_FLOAT_SETTLEMENT
                ? AccountType.SYS_PURCHASE_CLEARING : AccountType.SYS_APP_REVENUE;
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID counter = accounts.ensure(AccountKey.system(ctx.tenantId(), counterType, appCode), now);
            UUID floatId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.AGENT_FLOAT, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(counter, floatId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Account before = ledger.account(floatId);
            if (floatSide == Direction.DEBIT) {
                ledger.debit(floatId, amount, appCode).credit(counter, amount, appCode);
            } else {
                ledger.debit(counter, amount, appCode).credit(floatId, amount, appCode);
            }
            Map<String, Object> metadata = adminMetadata(description, before, before.balanceAfter(floatSide, amount));
            metadata.put(KEY_DIRECTION, floatSide.name());
            Journal journal = ledger.post(new Spec(type, appCode, userId, referenceType, referenceId, null, null,
                    description, metadata));
            return JournalView.of(journal, false);
        });
    }

    /**
     * MEMBER_TRANSFER: Dr CUSTOMER_WALLET[sender] / Cr CUSTOMER_WALLET[each recipient], one journal, so a distribution is
     * all-or-nothing and has one audit record. The sender's credits are drawn oldest-first (their lots shrink) and each
     * recipient gets a new lot, so whose credits were spent where stays traceable. The sender cannot go below zero.
     */
    public JournalView transfer(CommandContext ctx, String senderUserId, String appCode, List<TransferLeg> legs, String note) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID senderWallet = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, senderUserId), now);
            Map<UUID, Money> received = new LinkedHashMap<>();
            for (TransferLeg leg : legs) {
                UUID wallet = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, leg.recipientUserId()), now);
                received.merge(wallet, leg.amount(), Money::plus);
            }
            List<UUID> locked = new ArrayList<>(received.keySet());
            locked.add(senderWallet);
            Ledger ledger = new Ledger(ctx, locked, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money total = received.values().stream().reduce(Money.ZERO, Money::plus);
            ledger.debit(senderWallet, total, appCode);
            received.forEach((wallet, amount) -> ledger.credit(wallet, amount, appCode));
            Journal journal = ledger.post(new Spec(JournalType.MEMBER_TRANSFER, appCode, senderUserId, null, null, null,
                    null, note, Metadata.of(KEY_NOTE, note, KEY_RECIPIENT_COUNT, received.size())));
            allocate(senderWallet, journal.id(), null, total, appCode, AllocationStatus.ALLOCATED, now);
            received.forEach((wallet, amount) -> lots.insertLot(new CreditLot(UUID.randomUUID(), wallet, journal.id(),
                    appCode, LotSourceType.TRANSFER, null, amount, amount, null, now)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * OFFLINE_COLLECTION: Dr COLLECTOR_CASH / Cr SYS_APP_REVENUE[app]. A staff member records a fee they took in cash
     * (or another offline mode); the money is theirs to hand over until {@link #offlineSettlement} confirms it. No
     * customer credits are issued: this tracks money, not wallet credits.
     */
    public JournalView offlineCollection(CommandContext ctx, String collectorUserId, String appCode, Money amount,
                                         String referenceType, String referenceId, String note) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID cash = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.COLLECTOR_CASH, collectorUserId), now);
            UUID revenue = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(cash, revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(cash, amount, appCode).credit(revenue, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.OFFLINE_COLLECTION, appCode, collectorUserId,
                    referenceType, referenceId, null, null, note,
                    Metadata.of(KEY_COLLECTOR_USER_ID, collectorUserId, KEY_NOTE, note)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * OFFLINE_SETTLEMENT: Dr SYS_CASH_RECEIVED[app] / Cr COLLECTOR_CASH. The confirming department says the money
     * reached the organization. The collector can never settle more than they hold (the account floor is zero).
     */
    public JournalView offlineSettlement(CommandContext ctx, String collectorUserId, String appCode, Money amount,
                                         String referenceType, String referenceId, String note) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID cash = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.COLLECTOR_CASH, collectorUserId), now);
            UUID received = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_CASH_RECEIVED, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(cash, received), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(received, amount, appCode).credit(cash, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.OFFLINE_SETTLEMENT, appCode, collectorUserId,
                    referenceType, referenceId, null, null, note,
                    Metadata.of(KEY_COLLECTOR_USER_ID, collectorUserId, KEY_NOTE, note)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * WRITE_OFF: Dr SYS_WRITE_OFF[app] / Cr COLLECTOR_CASH. The organization accepts that cash a collector held is lost. A
     * collector can never be written off for more than they hold (the account floor is zero).
     */
    public JournalView writeOff(CommandContext ctx, String collectorUserId, String appCode, Money amount, String referenceType,
                                String referenceId, String note) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID cash = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.COLLECTOR_CASH, collectorUserId), now);
            UUID loss = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_WRITE_OFF, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(cash, loss), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(loss, amount, appCode).credit(cash, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.WRITE_OFF, appCode, collectorUserId,
                    referenceType, referenceId, null, null, note,
                    Metadata.of(KEY_COLLECTOR_USER_ID, collectorUserId, KEY_NOTE, note)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * AGENT_LOAD: Dr AGENT_FLOAT / Cr CUSTOMER_WALLET, new lot (source app, agent). Enforces the agent's daily cap
     * and float plus credit limit, and links the customer to the agent when the customer has no ACTIVE link.
     */
    public JournalView agentLoad(CommandContext ctx, String agentUserId, String customerUserId, String appCode,
                                 Money amount, String note, Money maxDailyLoad) {
        return agentLoad(ctx, agentUserId, customerUserId, appCode, amount, note, maxDailyLoad, FundingSource.AGENT_FLOAT);
    }

    /**
     * AGENT_LOAD with its funding source. From {@code AGENT_FLOAT}: Dr AGENT_FLOAT / Cr CUSTOMER_WALLET. From
     * {@code CASH_FROM_CUSTOMER}: Dr COLLECTOR_CASH / Cr CUSTOMER_WALLET, so the agent needs no float and the cash they
     * took is tracked until it is handed over (OFFLINE_SETTLEMENT). Both create the customer's credit lot.
     */
    public JournalView agentLoad(CommandContext ctx, String agentUserId, String customerUserId, String appCode,
                                 Money amount, String note, Money maxDailyLoad, FundingSource source) {
        AccountType fundingAccount = source == FundingSource.CASH_FROM_CUSTOMER
                ? AccountType.COLLECTOR_CASH : AccountType.AGENT_FLOAT;
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID floatId = accounts.ensure(AccountKey.party(ctx.tenantId(), fundingAccount, agentUserId), now);
            UUID walletId = accounts.ensure(
                    AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, customerUserId), now);
            Ledger ledger = new Ledger(ctx, List.of(floatId, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money loadedToday = journals.sumPostedTotals(ctx.tenantId(), JournalType.AGENT_LOAD, agentUserId,
                    now.truncatedTo(ChronoUnit.DAYS));
            if (loadedToday.plus(amount).greaterThan(maxDailyLoad)) {
                throw new WalletDomainException(WalletErrorCode.LIMIT_EXCEEDED,
                        "Daily load limit of " + maxDailyLoad + " credits reached");
            }
            ledger.debit(floatId, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.AGENT_LOAD, appCode, customerUserId, null, null, null,
                    null, note, Metadata.of(KEY_AGENT_USER_ID, agentUserId, KEY_NOTE, note, KEY_FUNDING_SOURCE, source)));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode, LotSourceType.AGENT_LOAD,
                    agentUserId, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /** ADMIN_GRANT: Dr SYS_ISSUANCE[app] / Cr CUSTOMER_WALLET, new lot. */
    public JournalView grant(CommandContext ctx, String userId, String appCode, Money amount, String reason) {
        return grant(ctx, userId, appCode, amount, reason, null, null);
    }

    /**
     * ADMIN_GRANT with the caller's business reference (e.g. a referral reward granted by an app backend):
     * Dr SYS_ISSUANCE[app] / Cr CUSTOMER_WALLET, new lot.
     */
    public JournalView grant(CommandContext ctx, String userId, String appCode, Money amount, String reason,
                             String referenceType, String referenceId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID issuance = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_ISSUANCE, appCode), now);
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(issuance, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Account before = ledger.account(walletId);
            ledger.debit(issuance, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.ADMIN_GRANT, appCode, userId, referenceType, referenceId, null, null,
                    reason, adminMetadata(reason, before, before.balanceAfter(Direction.CREDIT, amount))));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode, LotSourceType.ADMIN_GRANT,
                    null, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /** PURCHASE: Dr SYS_PURCHASE_CLEARING[app] / Cr CUSTOMER_WALLET, new lot. */
    public JournalView purchase(CommandContext ctx, String userId, String appCode, Money amount, String paymentId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID clearing = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_PURCHASE_CLEARING, appCode), now);
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(clearing, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(clearing, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.PURCHASE, appCode, userId,
                    WalletDomainConstants.REFERENCE_PAYMENT, paymentId, null, null, null, null));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode, LotSourceType.PURCHASE,
                    null, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /**
     * OPENING_BALANCE: Dr SYS_OPENING_BALANCE[app] / Cr CUSTOMER_WALLET, new lot, no commission. Carries over a balance
     * another system held for the user. At most one POSTED opening balance exists per user and app; a different key for
     * the same user and app is refused (IDEMPOTENCY_CONFLICT) so a second run can not double the balance.
     */
    public JournalView openingBalance(CommandContext ctx, String userId, String appCode, Money amount,
                                      String sourceSystem, String sourceRef) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID clearing = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_OPENING_BALANCE, appCode), now);
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(clearing, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (journals.existsPosted(ctx.tenantId(), JournalType.OPENING_BALANCE, userId, appCode)) {
                throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                        "An opening balance was already booked for this user and app");
            }
            ledger.debit(clearing, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.OPENING_BALANCE, appCode, userId, sourceSystem,
                    sourceRef, null, null, null,
                    Metadata.of(KEY_SOURCE_SYSTEM, sourceSystem, KEY_SOURCE_REF, sourceRef)));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode,
                    LotSourceType.OPENING_BALANCE, null, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /**
     * REFUND_CREDIT: Dr SYS_REFUND_CLEARING[app] / Cr CUSTOMER_WALLET, new lot, no commission. A refund of a payment taken
     * outside the wallet (gateway, booking) whose destination is the wallet; the reference is the refund id.
     */
    public JournalView refundCredit(CommandContext ctx, String userId, String appCode, Money amount, String paymentId,
                                    String refundId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID clearing = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_REFUND_CLEARING, appCode), now);
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(clearing, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(clearing, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.REFUND_CREDIT, appCode, userId,
                    WalletDomainConstants.REFERENCE_REFUND, refundId, null, null, null,
                    Metadata.of(KEY_PAYMENT_ID, paymentId, KEY_REFUND_ID, refundId)));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode,
                    LotSourceType.REFUND_CREDIT, null, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /**
     * FRANCHISE_AGENT_ALLOCATION: Dr SYS_FRANCHISE_ALLOCATION[app] / Cr the agent's CUSTOMER_WALLET (their one central wallet),
     * a new lot. The reference is the franchise membership id (one allocation per membership, V14 guard).
     */
    public JournalView franchiseAgentAllocation(CommandContext ctx, String userId, String appCode, Money amount, String franchiseId,
                                                String memberId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID allocation = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_FRANCHISE_ALLOCATION, appCode), now);
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(allocation, walletId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(allocation, amount, appCode).credit(walletId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.FRANCHISE_AGENT_ALLOCATION, appCode, userId,
                    WalletDomainConstants.REFERENCE_FRANCHISE_AGENT, memberId, null, null,
                    FRANCHISE_ALLOCATION_DESCRIPTION + franchiseId,
                    Metadata.of(KEY_FRANCHISE_ID, franchiseId, KEY_MEMBER_ID, memberId)));
            lots.insertLot(new CreditLot(UUID.randomUUID(), walletId, journal.id(), appCode,
                    LotSourceType.FRANCHISE_AGENT_ALLOCATION, null, amount, amount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /**
     * FRANCHISE_COMMISSION: Dr SYS_COMMISSION_EXPENSE[app] (the total) / Cr each recipient's CUSTOMER_WALLET, a new lot each, in
     * one journal with no commission of its own. {@code byUser} is already summed per recipient. The reference is the franchise
     * ledger's event id.
     */
    public JournalView franchiseCommission(CommandContext ctx, String appCode, String franchiseId, String eventId,
                                           java.util.Map<String, Money> byUser) {
        return franchiseCommission(ctx, appCode, franchiseId, eventId, byUser, List.of());
    }

    /**
     * As {@link #franchiseCommission(CommandContext, String, String, String, java.util.Map)}, and the journal's metadata keeps
     * every share ({@code shares}: user, party, party reference, amount, plan id and version) and its description names the
     * event, so a statement line can be traced to the franchise ledger entry (same event id, party and recipient).
     */
    public JournalView franchiseCommission(CommandContext ctx, String appCode, String franchiseId, String eventId,
                                           java.util.Map<String, Money> byUser, List<WalletCommands.FranchiseShare> details) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID expense = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_COMMISSION_EXPENSE, appCode), now);
            java.util.Map<String, UUID> wallets = new java.util.LinkedHashMap<>();
            byUser.keySet().forEach(userId -> wallets.put(userId,
                    accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now)));
            List<UUID> locked = new java.util.ArrayList<>();
            locked.add(expense);
            locked.addAll(wallets.values());
            Ledger ledger = new Ledger(ctx, locked, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money total = byUser.values().stream().reduce(Money.ZERO, Money::plus);
            ledger.debit(expense, total, appCode);
            byUser.forEach((userId, amount) -> ledger.credit(wallets.get(userId), amount, appCode));
            Journal journal = ledger.post(new Spec(JournalType.FRANCHISE_COMMISSION, appCode, null,
                    WalletDomainConstants.REFERENCE_FRANCHISE_EVENT, eventId, null, null,
                    FRANCHISE_COMMISSION_DESCRIPTION + eventId,
                    Metadata.of(KEY_FRANCHISE_ID, franchiseId, KEY_FRANCHISE_SHARES, franchiseShares(details))));
            byUser.forEach((userId, amount) -> lots.insertLot(new CreditLot(UUID.randomUUID(), wallets.get(userId),
                    journal.id(), appCode, LotSourceType.FRANCHISE_COMMISSION, null, amount, amount, null, now)));
            return JournalView.of(journal, false);
        });
    }

    /** The shares as stored in the journal's metadata; the party reference is the recipient's user id. */
    private static List<Map<String, Object>> franchiseShares(List<WalletCommands.FranchiseShare> details) {
        return details.stream().map(s -> Metadata.of(KEY_USER_ID, s.userId(), KEY_PARTY, s.party(),
                KEY_PARTY_REF, s.userId(), KEY_AMOUNT, Money.of(s.amount()).toString(), KEY_PLAN_ID, s.planId(),
                KEY_PLAN_VERSION, s.planVersion())).toList();
    }

    // ------------------------------------------------------------------ spending journals

    /** CONSUME: Dr CUSTOMER_WALLET / Cr SYS_APP_REVENUE[app], FIFO lot allocations. */
    public JournalView consume(CommandContext ctx, String userId, String appCode, Money amount, String referenceType,
                               String referenceId, String description) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            UUID revenue = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(walletId, revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(walletId, amount, appCode).credit(revenue, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.CONSUME, appCode, userId, referenceType, referenceId,
                    null, null, description, null));
            allocate(walletId, journal.id(), null, amount, appCode, AllocationStatus.ALLOCATED, now);
            return JournalView.of(journal, false);
        });
    }

    /**
     * RIDE_SETTLEMENT: Dr CUSTOMER_WALLET[payer] the whole fare / Cr CUSTOMER_WALLET[payee] the fare minus the fee /
     * Cr SYS_APP_REVENUE[app] the fee, in one journal, so nobody is paid unless everybody is. The payer's credits are
     * drawn oldest-first and the payee gets a new lot. Agent commission does not apply: the platform's cut is the fee.
     * A driver's balance sits in a CUSTOMER_WALLET keyed by their user id, the one pooled wallet every person has.
     */
    public JournalView settleRide(CommandContext ctx, String payerUserId, String payeeUserId, String appCode, Money amount,
                                  Money platformFee, String referenceType, String referenceId, String description) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID payerWallet = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, payerUserId), now);
            UUID payeeWallet = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, payeeUserId), now);
            // A zero-fee settlement writes no revenue line, so it neither creates nor locks the app's shared revenue
            // account (the busiest lock of the app).
            boolean withFee = platformFee.isPositive();
            UUID revenue = withFee
                    ? accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now)
                    : null;
            Ledger ledger = new Ledger(ctx, withFee ? List.of(payerWallet, payeeWallet, revenue)
                    : List.of(payerWallet, payeeWallet), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money payeeAmount = amount.minus(platformFee);
            ledger.debit(payerWallet, amount, appCode).credit(payeeWallet, payeeAmount, appCode);
            if (withFee) {
                ledger.credit(revenue, platformFee, appCode);
            }
            Journal journal = ledger.post(new Spec(JournalType.RIDE_SETTLEMENT, appCode, payerUserId, referenceType,
                    referenceId, null, null, description, Metadata.of(KEY_PAYEE_USER_ID, payeeUserId,
                    KEY_PAYEE_AMOUNT, payeeAmount.toString(), KEY_PLATFORM_FEE, platformFee.toString())));
            allocate(payerWallet, journal.id(), null, amount, appCode, AllocationStatus.ALLOCATED, now);
            lots.insertLot(new CreditLot(UUID.randomUUID(), payeeWallet, journal.id(), appCode, LotSourceType.RIDE_EARNING,
                    null, payeeAmount, payeeAmount, null, now));
            return JournalView.of(journal, false);
        });
    }

    /**
     * RIDE_SETTLEMENT paying the driver into their earnings (docs/OPERATING_MODEL_DESIGN.md, section 6): Dr CUSTOMER_WALLET[payer]
     * the fare / Cr SYS_APP_REVENUE the fee / Cr DRIVER_DUES[payee] what the driver owes, up to their share / Cr
     * DRIVER_EARNINGS[payee] the rest. The driver's share is payout money, not spendable credits, so it gets no lot.
     */
    public JournalView settleRideToEarnings(CommandContext ctx, String payerUserId, String payeeUserId, String appCode, Money amount,
                                            Money platformFee, String referenceType, String referenceId, String description) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID payerWallet = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, payerUserId), now);
            DriverAccounts driver = driverAccounts(ctx, payeeUserId, now);
            UUID revenue = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(payerWallet, driver.earnings(), driver.dues(), revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money share = amount.minus(platformFee);
            ledger.debit(payerWallet, amount, appCode);
            creditIfPositive(ledger, revenue, platformFee, appCode);
            Money recovered = creditShare(ledger, driver, share, appCode);
            Journal journal = ledger.post(new Spec(JournalType.RIDE_SETTLEMENT, appCode, payerUserId, referenceType,
                    referenceId, null, null, description, Metadata.of(KEY_PAYEE_USER_ID, payeeUserId,
                    KEY_PAYEE_AMOUNT, share.toString(), KEY_PLATFORM_FEE, platformFee.toString(),
                    KEY_DUES_RECOVERED, recovered.toString())));
            allocate(payerWallet, journal.id(), null, amount, appCode, AllocationStatus.ALLOCATED, now);
            return JournalView.of(journal, false);
        });
    }

    /**
     * RIDE_CASH_SALE: the driver kept the whole fare, so they owe the platform its fee. It is taken from their earnings first and
     * the rest becomes dues: Dr DRIVER_EARNINGS (up to its balance) / Dr DRIVER_DUES (the rest) / Cr SYS_APP_REVENUE (the fee).
     * A zero fee books nothing and is refused by the caller.
     */
    public JournalView rideCashSale(CommandContext ctx, String driverUserId, String appCode, Money platformFee, String rideId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            DriverAccounts driver = driverAccounts(ctx, driverUserId, now);
            UUID revenue = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(driver.earnings(), driver.dues(), revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Money fromEarnings = ledger.account(driver.earnings()).balance().min(platformFee);
            Money owed = platformFee.minus(fromEarnings);
            if (fromEarnings.isPositive()) {
                ledger.debit(driver.earnings(), fromEarnings, appCode);
            }
            if (owed.isPositive()) {
                ledger.debit(driver.dues(), owed, appCode);
            }
            ledger.credit(revenue, platformFee, appCode);
            Journal journal = ledger.post(new Spec(JournalType.RIDE_CASH_SALE, appCode, driverUserId,
                    WalletDomainConstants.REFERENCE_RIDE, rideId, null, null, RIDE_CASH_SALE_DESCRIPTION + rideId,
                    Metadata.of(KEY_DRIVER_USER_ID, driverUserId, KEY_PLATFORM_FEE, platformFee.toString(),
                            KEY_EARNINGS_USED, fromEarnings.toString(), KEY_DUES_ADDED, owed.toString())));
            return JournalView.of(journal, false);
        });
    }

    /**
     * RIDE_GATEWAY_SALE: a ride paid through the gateway. Dr SYS_GATEWAY_CLEARING the fare / Cr SYS_APP_REVENUE the fee / Cr
     * DRIVER_DUES what the driver owes, up to their share / Cr DRIVER_EARNINGS the rest of the share.
     */
    public JournalView rideGatewaySale(CommandContext ctx, String driverUserId, String appCode, Money fare, Money platformFee,
                                       String rideId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            DriverAccounts driver = driverAccounts(ctx, driverUserId, now);
            UUID clearing = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_GATEWAY_CLEARING, appCode), now);
            UUID revenue = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(driver.earnings(), driver.dues(), clearing, revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(clearing, fare, appCode);
            creditIfPositive(ledger, revenue, platformFee, appCode);
            Money recovered = creditShare(ledger, driver, fare.minus(platformFee), appCode);
            Journal journal = ledger.post(new Spec(JournalType.RIDE_GATEWAY_SALE, appCode, driverUserId,
                    WalletDomainConstants.REFERENCE_RIDE, rideId, null, null, RIDE_GATEWAY_SALE_DESCRIPTION + rideId,
                    Metadata.of(KEY_DRIVER_USER_ID, driverUserId, KEY_PLATFORM_FEE, platformFee.toString(),
                            KEY_PAYEE_AMOUNT, fare.minus(platformFee).toString(), KEY_DUES_RECOVERED, recovered.toString())));
            return JournalView.of(journal, false);
        });
    }

    /**
     * DRIVER_PAYOUT: Dr DRIVER_EARNINGS / Cr SYS_PAYOUT_CLEARING. INSUFFICIENT_BALANCE when it is more than the earnings, so a
     * driver can never be paid more than they earned (dues are always recovered from earnings first, see {@link #creditShare}).
     */
    public JournalView driverPayout(CommandContext ctx, String driverUserId, String appCode, Money amount, String payoutId) {
        return payoutJournal(ctx, driverUserId, appCode, amount, payoutId, JournalType.DRIVER_PAYOUT, DRIVER_PAYOUT_DESCRIPTION);
    }

    /**
     * PROMOTION_CREDIT: a credit the platform pays for a promotion (a driver subscription's cashback). Dr SYS_PROMOTION_EXPENSE[app] /
     * Cr DRIVER_DUES (what the driver owes, recovered first, see {@link #creditShare}) / Cr DRIVER_EARNINGS (the rest). The reference
     * is the promotion and the event id, booked once per event id (V23).
     */
    public JournalView promotionCredit(CommandContext ctx, String driverUserId, String appCode, Money amount, String reference,
                                       String eventId) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            DriverAccounts driver = driverAccounts(ctx, driverUserId, now);
            UUID expense = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_PROMOTION_EXPENSE, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(driver.earnings(), driver.dues(), expense), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(expense, amount, appCode);
            Money recovered = creditShare(ledger, driver, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.PROMOTION_CREDIT, appCode, driverUserId, reference, eventId, null, null,
                    PROMOTION_CREDIT_DESCRIPTION + reference + " " + eventId,
                    Metadata.of(KEY_DRIVER_USER_ID, driverUserId, KEY_DUES_RECOVERED, recovered.toString())));
            return JournalView.of(journal, false);
        });
    }

    /** DRIVER_PAYOUT_RETURN: a payout the bank sent back. Dr SYS_PAYOUT_CLEARING / Cr DRIVER_EARNINGS. */
    public JournalView driverPayoutReturn(CommandContext ctx, String driverUserId, String appCode, Money amount, String payoutId) {
        return payoutJournal(ctx, driverUserId, appCode, amount, payoutId, JournalType.DRIVER_PAYOUT_RETURN,
                DRIVER_PAYOUT_RETURN_DESCRIPTION);
    }

    /**
     * EARNINGS_PAYOUT: an approved agent or franchise payout sent to the bank: Dr AGENT_EARNINGS or FRANCHISE_EARNINGS / Cr
     * SYS_PAYOUT_CLEARING[app]. INSUFFICIENT_BALANCE when it is more than the settled earnings (pending earnings sit in another
     * account, so they can never be paid out); ACCOUNT_FROZEN on a frozen account. EARNINGS_PAYOUT_RETURN runs the other way and
     * completes an earlier payout, so it posts to a frozen account too.
     *
     * @param earningsType AGENT_EARNINGS or FRANCHISE_EARNINGS
     * @param ownerId      the agent's user id or the franchise id
     * @param returned     true for the return of the payout by the bank
     */
    public JournalView earningsPayout(CommandContext ctx, AccountType earningsType, String ownerId, String appCode, Money amount,
                                      String payoutId, boolean returned) {
        if (earningsType != AccountType.AGENT_EARNINGS && earningsType != AccountType.FRANCHISE_EARNINGS) {
            throw new IllegalArgumentException("Only agent or franchise earnings are paid out here, not " + earningsType);
        }
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID earnings = accounts.ensure(AccountKey.party(ctx.tenantId(), earningsType, ownerId), now);
            UUID clearing = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_PAYOUT_CLEARING, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(earnings, clearing), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (returned) {
                ledger.debit(clearing, amount, appCode).credit(earnings, amount, appCode);
            } else {
                ledger.debit(earnings, amount, appCode).credit(clearing, amount, appCode);
            }
            JournalType type = returned ? JournalType.EARNINGS_PAYOUT_RETURN : JournalType.EARNINGS_PAYOUT;
            Journal journal = ledger.post(new Spec(type, appCode, ownerId, WalletDomainConstants.REFERENCE_EARNINGS_PAYOUT, payoutId,
                    null, null, (returned ? DRIVER_PAYOUT_RETURN_DESCRIPTION : DRIVER_PAYOUT_DESCRIPTION) + payoutId,
                    Metadata.of(KEY_PAYOUT_OWNER_TYPE, earningsType.ownerType().name(), KEY_PAYOUT_OWNER_ID, ownerId)));
            return JournalView.of(journal, false);
        });
    }

    private JournalView payoutJournal(CommandContext ctx, String driverUserId, String appCode, Money amount, String payoutId,
                                      JournalType type, String description) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID earnings = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.DRIVER_EARNINGS, driverUserId), now);
            UUID clearing = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_PAYOUT_CLEARING, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(earnings, clearing), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (type == JournalType.DRIVER_PAYOUT) {
                ledger.debit(earnings, amount, appCode).credit(clearing, amount, appCode);
            } else {
                ledger.debit(clearing, amount, appCode).credit(earnings, amount, appCode);
            }
            Journal journal = ledger.post(new Spec(type, appCode, driverUserId, WalletDomainConstants.REFERENCE_DRIVER_PAYOUT,
                    payoutId, null, null, description + payoutId, Metadata.of(KEY_DRIVER_USER_ID, driverUserId)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * SALE booked at once (settled): see {@link #sale(CommandContext, WalletCommands.Sale, Money, List, boolean)}.
     */
    public JournalView sale(CommandContext ctx, WalletCommands.Sale sale, Money gross, List<SaleLine> shares) {
        return sale(ctx, sale, gross, shares, false);
    }

    /**
     * SALE: one sale with every party's share (docs/OPERATING_MODEL_DESIGN.md, section 6). The source pays the gross (for CASH the
     * gross less the provider's share, which the provider kept), it passes through SYS_SALES[app] and leaves to the parties:
     * PLATFORM to revenue, TAX to tax payable, CUSTOMER_POOL to the pool, a USER share to the person's wallet (a new lot), an AGENT
     * or FRANCHISE share to their payable earnings, the provider's share to their earnings (dues recovered first), and a share with
     * no party id to unassigned shares. Shares and gross are checked to add up by the caller. The reference is the request type and
     * the sale's event id.
     * <p>
     * When {@code pending} (a gateway or cash sale whose money has not arrived, docs/FRANCHISE_PLAN.md D7), every share that names a
     * person, agent, franchise or provider is credited to the pending twin of its account instead (no lot, no dues recovery yet) and
     * the journal is PENDING until {@link #settleSale} or {@link #cancelSale}. A sale with nothing to park is SETTLED at once.
     */
    public JournalView sale(CommandContext ctx, WalletCommands.Sale sale, Money gross, List<SaleLine> shares, boolean pending) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            String appCode = sale.appCode();
            WalletCommands.SaleSource source = sale.source();
            String provider = shares.stream().filter(s -> s.partyType() == WalletCommands.SharePartyType.PROVIDER && s.userId() != null)
                    .map(SaleLine::userId).findFirst().orElse(null);
            UUID salesAccount = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_SALES, appCode), now);
            List<UUID> lock = new ArrayList<>(List.of(salesAccount));
            UUID payer = null;
            UUID clearing = null;
            DriverAccounts providerAccounts = provider == null ? null : driverAccounts(ctx, provider, now);
            DriverAccounts payingDriver = null;
            switch (source) {
                case WALLET -> payer = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, sale.payerUserId()), now);
                case GATEWAY -> clearing = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_GATEWAY_CLEARING, appCode), now);
                case OFFLINE -> clearing = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_OFFLINE_SALES, appCode), now);
                case EARNINGS -> payingDriver = driverAccounts(ctx, sale.payerUserId(), now);
                case CASH -> { }
            }
            if (payer != null) {
                lock.add(payer);
            }
            if (payingDriver != null && (providerAccounts == null || !payingDriver.equals(providerAccounts))) {
                lock.add(payingDriver.earnings());
                lock.add(payingDriver.dues());
            }
            if (clearing != null) {
                lock.add(clearing);
            }
            if (providerAccounts != null) {
                lock.add(providerAccounts.earnings());
                lock.add(providerAccounts.dues());
            }
            List<SaleTarget> targets = new ArrayList<>();
            for (SaleLine share : shares) {
                if (source == WalletCommands.SaleSource.CASH && share.partyType() == WalletCommands.SharePartyType.PROVIDER) {
                    continue; // the provider kept their share in cash
                }
                boolean parked = pending && share.earns();
                UUID target;
                if (parked) {
                    target = accounts.ensure(AccountKey.party(ctx.tenantId(), payableType(share.partyType()).pendingTwin(),
                            share.userId()), now);
                } else if (share.partyType() == WalletCommands.SharePartyType.PROVIDER && share.userId() != null) {
                    target = providerAccounts.earnings();
                } else {
                    target = saleTarget(ctx, share, appCode, now);
                }
                targets.add(new SaleTarget(share, target, parked));
                lock.add(target);
            }
            Ledger ledger = new Ledger(ctx, lock, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (payer != null && ledger.account(payer).status() != AccountStatus.ACTIVE) {
                throw new WalletDomainException(WalletErrorCode.ACCOUNT_FROZEN, "The payer's wallet is " + ledger.account(payer).status());
            }
            Money through = targets.stream().map(t -> t.share().amount()).reduce(Money.ZERO, Money::plus);
            if (!through.isPositive()) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "A sale must move some money");
            }
            Money earningsUsed = null;
            Money duesAdded = null;
            switch (source) {
                case WALLET -> ledger.debit(payer, through, appCode);
                case GATEWAY, OFFLINE -> ledger.debit(clearing, through, appCode);
                case EARNINGS -> {
                    // the driver's earnings pay first; what they do not cover is owed (dues), recovered from later earnings
                    earningsUsed = ledger.account(payingDriver.earnings()).balance().min(through);
                    duesAdded = through.minus(earningsUsed);
                    if (earningsUsed.isPositive()) {
                        ledger.debit(payingDriver.earnings(), earningsUsed, appCode);
                    }
                    if (duesAdded.isPositive()) {
                        ledger.debit(payingDriver.dues(), duesAdded, appCode);
                    }
                }
                case CASH -> {
                    Money fromEarnings = ledger.account(providerAccounts.earnings()).balance().min(through);
                    if (fromEarnings.isPositive()) {
                        ledger.debit(providerAccounts.earnings(), fromEarnings, appCode);
                    }
                    if (through.minus(fromEarnings).isPositive()) {
                        ledger.debit(providerAccounts.dues(), through.minus(fromEarnings), appCode);
                    }
                }
            }
            ledger.credit(salesAccount, through, appCode).debit(salesAccount, through, appCode);
            Money recovered = Money.ZERO;
            for (SaleTarget target : targets) {
                SaleLine share = target.share();
                if (!target.parked() && share.partyType() == WalletCommands.SharePartyType.PROVIDER && share.userId() != null) {
                    recovered = recovered.plus(creditShare(ledger, providerAccounts, share.amount(), appCode));
                } else {
                    ledger.credit(target.account(), share.amount(), appCode);
                }
            }
            boolean anyParked = targets.stream().anyMatch(SaleTarget::parked);
            Journal journal = ledger.post(new Spec(JournalType.SALE, appCode, source == WalletCommands.SaleSource.WALLET
                    || source == WalletCommands.SaleSource.OFFLINE || source == WalletCommands.SaleSource.EARNINGS
                    ? sale.payerUserId() : provider, sale.requestType(), sale.eventId(), null, null,
                    SALE_DESCRIPTION + sale.requestType() + " " + sale.eventId(),
                    Metadata.of(KEY_SALE_SOURCE, source.name(), KEY_SALE_GROSS, gross.toString(), KEY_DUES_RECOVERED, recovered.toString(),
                            KEY_EARNINGS_USED, earningsUsed == null ? null : earningsUsed.toString(),
                            KEY_DUES_ADDED, duesAdded == null ? null : duesAdded.toString(),
                            KEY_COLLECTOR_USER_ID, source == WalletCommands.SaleSource.OFFLINE ? sale.payerUserId() : "",
                            KEY_SALE_EVENT_TYPE, sale.eventType() == null ? "" : sale.eventType(),
                            KEY_SALE_CHANNEL, sale.channel() == null ? "" : sale.channel(),
                            KEY_SETTLEMENT, anyParked ? SettlementStatus.PENDING.name() : SettlementStatus.SETTLED.name(),
                            KEY_SALE_SHARES, shareMetadata(shares))));
            journals.setSettlement(journal.id(), anyParked ? SettlementStatus.PENDING : SettlementStatus.SETTLED, anyParked ? null : now);
            if (payer != null) {
                allocate(payer, journal.id(), null, through, appCode, AllocationStatus.ALLOCATED, now);
            }
            for (SaleTarget target : targets) {
                if (!target.parked() && target.share().spendable()) {
                    lots.insertLot(new CreditLot(UUID.randomUUID(), target.account(), journal.id(), appCode, LotSourceType.SALE_SHARE,
                            null, target.share().amount(), target.share().amount(), null, now));
                }
            }
            return JournalView.of(journal, false);
        });
    }

    /**
     * SALE_SETTLEMENT: the money of a PENDING sale arrived (Payment captured the gateway payment, or the provider handed the cash
     * over). Every earnings share the sale parked is moved in one journal: Dr each pending twin / Cr its payable account (a person's
     * wallet share as a new SALE_SHARE lot, a provider's share recovering their dues first). Idempotent: a sale already SETTLED (or
     * booked settled) answers its settlement (or the sale) as a replay, whatever the key; a CANCELLED sale is SALE_NOT_PENDING.
     */
    public JournalView settleSale(CommandContext ctx, String eventId) {
        Journal sale = journals.findLatestByReference(ctx.tenantId(), JournalType.SALE, eventId).orElseThrow(() -> notFound("Sale"));
        Optional<JournalView> already = settledAnswer(sale);
        if (already.isPresent()) {
            return already.get();
        }
        List<LedgerEntry> parked = parkedEntries(sale);
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            List<UUID> lock = new ArrayList<>();
            Map<UUID, UUID> payableOf = new LinkedHashMap<>();
            Map<UUID, DriverAccounts> providerOf = new HashMap<>();
            for (LedgerEntry entry : parked) {
                Account pendingAccount = accounts.findById(entry.accountId()).orElseThrow(() -> notFound("Account"));
                lock.add(pendingAccount.id());
                if (pendingAccount.accountType().settlesTo() == AccountType.DRIVER_EARNINGS) {
                    DriverAccounts driver = driverAccounts(ctx, pendingAccount.ownerId(), now);
                    providerOf.put(pendingAccount.id(), driver);
                    lock.add(driver.earnings());
                    lock.add(driver.dues());
                } else {
                    UUID payable = accounts.ensure(AccountKey.party(ctx.tenantId(), pendingAccount.accountType().settlesTo(),
                            pendingAccount.ownerId()), now);
                    payableOf.put(pendingAccount.id(), payable);
                    lock.add(payable);
                }
            }
            Ledger ledger = new Ledger(ctx, lock, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            // read again under the locks: a concurrent settle or cancel of the same sale holds the same pending accounts
            Optional<JournalView> settledMeanwhile = settledAnswer(journals.findById(sale.id()).orElseThrow(() -> notFound("Sale")));
            if (settledMeanwhile.isPresent()) {
                return settledMeanwhile.get();
            }
            Money recovered = Money.ZERO;
            List<UUID> walletCredits = new ArrayList<>();
            for (LedgerEntry entry : parked) {
                ledger.debit(entry.accountId(), entry.amount(), entry.appCode());
                DriverAccounts driver = providerOf.get(entry.accountId());
                if (driver != null) {
                    recovered = recovered.plus(creditShare(ledger, driver, entry.amount(), entry.appCode()));
                } else {
                    UUID payable = payableOf.get(entry.accountId());
                    ledger.credit(payable, entry.amount(), entry.appCode());
                    if (ledger.account(payable).accountType() == AccountType.CUSTOMER_WALLET) {
                        walletCredits.add(payable);
                    }
                }
            }
            Journal settlement = ledger.post(new Spec(JournalType.SALE_SETTLEMENT, sale.appCode(), sale.subjectUserId(),
                    sale.referenceType(), sale.referenceId(), null, sale.id(), SALE_SETTLEMENT_DESCRIPTION + sale.referenceType() + " "
                    + sale.referenceId(), Metadata.of(KEY_SALE_EVENT_ID, sale.referenceId(), KEY_SALE_JOURNAL_ID, sale.id().toString(),
                    KEY_DUES_RECOVERED, recovered.toString())));
            for (int i = 0; i < parked.size(); i++) {
                LedgerEntry entry = parked.get(i);
                UUID payable = payableOf.get(entry.accountId());
                if (payable != null && walletCredits.contains(payable)) {
                    lots.insertLot(new CreditLot(UUID.randomUUID(), payable, settlement.id(), entry.appCode(), LotSourceType.SALE_SHARE,
                            null, entry.amount(), entry.amount(), null, now));
                }
            }
            if (!journals.moveSettlement(sale.id(), SettlementStatus.PENDING, SettlementStatus.SETTLED, now)) {
                throw new WalletDomainException(WalletErrorCode.SALE_NOT_PENDING, "The sale was settled or cancelled meanwhile");
            }
            return JournalView.of(settlement, false);
        });
    }

    /**
     * Cancels a PENDING sale whose money will never arrive (gateway payment failed, cash never handed over): a REVERSAL journal
     * mirrors every line of the sale, the sale becomes REVERSED and its settlement CANCELLED. Idempotent: a sale already cancelled
     * answers its reversal as a replay, whatever the key; a settled sale is SALE_NOT_PENDING (refund it instead).
     */
    public JournalView cancelSale(CommandContext ctx, String eventId, String reason) {
        Journal sale = journals.findLatestByReference(ctx.tenantId(), JournalType.SALE, eventId).orElseThrow(() -> notFound("Sale"));
        Optional<JournalView> already = cancelledAnswer(sale);
        if (already.isPresent()) {
            return already.get();
        }
        List<LedgerEntry> entries = journals.entries(sale.id());
        Set<UUID> ids = new LinkedHashSet<>();
        entries.forEach(e -> ids.add(e.accountId()));
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            Ledger ledger = new Ledger(ctx, ids, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Journal current = journals.findById(sale.id()).orElseThrow(() -> notFound("Sale"));
            Optional<JournalView> cancelledMeanwhile = cancelledAnswer(current);
            if (cancelledMeanwhile.isPresent()) {
                return cancelledMeanwhile.get();
            }
            Journal reversal = reverseOne(ledger, current, entries, reason, ctx, now);
            if (!journals.moveSettlement(sale.id(), SettlementStatus.PENDING, SettlementStatus.CANCELLED, now)) {
                throw new WalletDomainException(WalletErrorCode.SALE_NOT_PENDING, "The sale was settled or cancelled meanwhile");
            }
            return JournalView.of(reversal, false);
        });
    }

    /** @return the answer for a sale that needs no settling (settled or booked settled), empty while it is PENDING */
    private Optional<JournalView> settledAnswer(Journal sale) {
        SettlementStatus status = journals.settlementStatus(sale.id()).orElse(SettlementStatus.SETTLED);
        if (status == SettlementStatus.CANCELLED || sale.status() != JournalStatus.POSTED) {
            throw new WalletDomainException(WalletErrorCode.SALE_NOT_PENDING, "The sale was cancelled; it can not be settled");
        }
        if (status == SettlementStatus.PENDING) {
            return Optional.empty();
        }
        return Optional.of(journals.findPostedByRelated(sale.id(), JournalType.SALE_SETTLEMENT)
                .map(j -> JournalView.of(j, true)).orElse(JournalView.of(sale, true)));
    }

    /** @return the reversal of a sale already cancelled, empty while it is PENDING; SALE_NOT_PENDING when it is settled */
    private Optional<JournalView> cancelledAnswer(Journal sale) {
        SettlementStatus status = journals.settlementStatus(sale.id()).orElse(SettlementStatus.SETTLED);
        if (status == SettlementStatus.CANCELLED) {
            return Optional.of(journals.findReversalOf(sale.id()).map(j -> JournalView.of(j, true)).orElse(JournalView.of(sale, true)));
        }
        if (status != SettlementStatus.PENDING || sale.status() != JournalStatus.POSTED) {
            throw new WalletDomainException(WalletErrorCode.SALE_NOT_PENDING, "The sale is " + (sale.status() == JournalStatus.POSTED
                    ? "settled; refund it instead" : "reversed"));
        }
        return Optional.empty();
    }

    /** @return the sale's credits to pending accounts (what a settlement moves), in posting order */
    private List<LedgerEntry> parkedEntries(Journal sale) {
        List<LedgerEntry> parked = new ArrayList<>();
        for (LedgerEntry e : journals.entries(sale.id())) {
            if (e.direction() == Direction.CREDIT && accounts.findById(e.accountId()).map(a -> a.accountType().pending()).orElse(false)) {
                parked.add(e);
            }
        }
        return parked;
    }

    private static List<Map<String, Object>> shareMetadata(List<SaleLine> shares) {
        return shares.stream().map(s -> Metadata.of("party", s.party().name(), "partyType", s.partyType().name(),
                "userId", s.userId() == null ? "" : s.userId(), "amount", s.amount().toString())).toList();
    }

    /**
     * SALE_REFUND: all or part of a POSTED sale given back after the buyer was refunded. The caller (Rider_FranchiseService, which
     * shares the refund in proportion) names each party's part; each part is debited from the account the sale credited for that
     * party (a person's SALE_SHARE lot of the sale is reduced by it), passes back through SYS_SALES[app] and is credited to the
     * sale's source: gateway clearing, offline sales cash (the collector holds that much less), or the payer's wallet (a new lot).
     * Refused (VALIDATION_ERROR) for a CASH sale or a provider share, a part the sale never credited, or more than the sale or a
     * share has left after earlier refunds; INSUFFICIENT_BALANCE when a person already spent the share. The sale stays POSTED.
     */
    public JournalView saleRefund(CommandContext ctx, WalletCommands.SaleRefund refund, Money amount, List<SaleLine> shares) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            Journal original = journals.findPostedByReference(ctx.tenantId(), JournalType.SALE, refund.saleEventId())
                    .orElseThrow(() -> notFound("Sale"));
            String appCode = original.appCode();
            if (!appCode.equals(refund.appCode())) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "The sale belongs to another app");
            }
            Map<String, Object> saleMetadata = original.metadata() == null ? Map.of() : original.metadata();
            WalletCommands.SaleSource source = WalletCommands.SaleSource.valueOf(String.valueOf(saleMetadata.get(KEY_SALE_SOURCE)));
            if (source == WalletCommands.SaleSource.CASH || source == WalletCommands.SaleSource.EARNINGS
                    || shares.stream().anyMatch(s -> s.partyType() == WalletCommands.SharePartyType.PROVIDER && s.userId() != null)) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "A cash or earnings sale, or a provider's share, is not refunded here");
            }
            if (journals.settlementStatus(original.id()).orElse(SettlementStatus.SETTLED) == SettlementStatus.PENDING) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "The sale is still pending (its money has not arrived); cancel it instead");
            }
            // a sale that waited for its money: its shares reached their accounts through the settlement, not the sale itself
            Optional<Journal> settlement = journals.findPostedByRelated(original.id(), JournalType.SALE_SETTLEMENT);
            UUID salesAccount = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_SALES, appCode), now);
            String collector = String.valueOf(saleMetadata.getOrDefault(KEY_COLLECTOR_USER_ID, ""));
            UUID back = switch (source) {
                case WALLET -> accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, original.subjectUserId()), now);
                case GATEWAY -> accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_GATEWAY_CLEARING, appCode), now);
                case OFFLINE -> accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_OFFLINE_SALES, appCode), now);
                case CASH, EARNINGS -> throw new IllegalStateException("refused above");
            };
            List<SaleTarget> targets = new ArrayList<>();
            List<UUID> lock = new ArrayList<>(List.of(salesAccount, back));
            for (SaleLine share : shares) {
                UUID target = saleTarget(ctx, share, appCode, now);
                targets.add(new SaleTarget(share, target, false));
                lock.add(target);
            }
            Ledger ledger = new Ledger(ctx, lock, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            // What the sale credited each account and what earlier refunds already took back (read under the locks).
            Map<UUID, Money> left = new HashMap<>();
            List<LedgerEntry> settled = settlement.map(j -> journals.entries(j.id())).orElse(List.of());
            Set<UUID> pendingAccounts = new LinkedHashSet<>();
            for (LedgerEntry e : settled) {
                if (e.direction() == Direction.DEBIT) {
                    pendingAccounts.add(e.accountId());
                } else {
                    left.merge(e.accountId(), e.amount(), Money::plus);
                }
            }
            for (LedgerEntry e : journals.entries(original.id())) {
                if (e.direction() == Direction.CREDIT && !e.accountId().equals(salesAccount) && !pendingAccounts.contains(e.accountId())) {
                    left.merge(e.accountId(), e.amount(), Money::plus);
                }
            }
            Money sourceLeft = Money.of(String.valueOf(saleMetadata.get(KEY_SALE_GROSS)));
            for (Journal earlier : journals.findAllByRelated(original.id(), JournalType.SALE_REFUND)) {
                for (LedgerEntry e : journals.entries(earlier.id())) {
                    if (e.direction() == Direction.DEBIT && !e.accountId().equals(salesAccount)) {
                        left.merge(e.accountId(), e.amount().negate(), Money::plus);
                    } else if (e.direction() == Direction.CREDIT && e.accountId().equals(back)) {
                        sourceLeft = sourceLeft.minus(e.amount());
                    }
                }
            }
            if (sourceLeft.lessThan(amount)) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "Only " + (sourceLeft.isNegative() ? Money.ZERO : sourceLeft) + " of this sale is left to refund");
            }
            for (SaleTarget target : targets) {
                Money shareLeft = left.getOrDefault(target.account(), Money.ZERO);
                if (shareLeft.lessThan(target.share().amount())) {
                    throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                            "The " + target.share().party() + " share of this sale has only " + shareLeft + " left to refund");
                }
                left.put(target.account(), shareLeft.minus(target.share().amount()));
                ledger.debit(target.account(), target.share().amount(), appCode);
            }
            ledger.credit(salesAccount, amount, appCode).debit(salesAccount, amount, appCode).credit(back, amount, appCode);
            // checked before anything is written: a person who already spent their share refuses the whole refund
            List<CreditLot> reducedLots = shareLotsAfterRefund(settlement.map(Journal::id).orElse(original.id()), original.id(), targets);
            Journal journal = ledger.post(new Spec(JournalType.SALE_REFUND, appCode, original.subjectUserId(), original.referenceType(),
                    refund.saleEventId(), null, original.id(), SALE_REFUND_DESCRIPTION + original.referenceType() + " " + refund.saleEventId(),
                    Metadata.of(KEY_SALE_SOURCE, source.name(), KEY_SALE_EVENT_ID, refund.saleEventId(),
                            KEY_REFUND_EVENT_ID, refund.refundEventId(), KEY_REFUND_AMOUNT, amount.toString(),
                            KEY_COLLECTOR_USER_ID, source == WalletCommands.SaleSource.OFFLINE ? collector : "",
                            KEY_SALE_SHARES, shareMetadata(shares))));
            reducedLots.forEach(lots::updateLot);
            if (source == WalletCommands.SaleSource.WALLET) {
                lots.insertLot(new CreditLot(UUID.randomUUID(), back, journal.id(), appCode, LotSourceType.REFUND_CREDIT,
                        null, amount, amount, null, now));
            }
            return JournalView.of(journal, false);
        });
    }

    /**
     * The sale's SALE_SHARE lots each person's refunded part comes from, reduced by it (written by the caller once the journal is
     * posted); a part already spent is refused.
     */
    private List<CreditLot> shareLotsAfterRefund(UUID lotJournalId, UUID saleJournalId, List<SaleTarget> targets) {
        List<CreditLot> saleLots = new ArrayList<>(lots.lotsBySourceJournal(lotJournalId));
        if (!lotJournalId.equals(saleJournalId)) {
            saleLots.addAll(lots.lotsBySourceJournal(saleJournalId));
        }
        Map<UUID, CreditLot> changed = new LinkedHashMap<>();
        for (SaleTarget target : targets) {
            if (!target.share().spendable()) {
                continue;
            }
            CreditLot lot = saleLots.stream().filter(l -> l.customerAccountId().equals(target.account())).findFirst()
                    .orElseThrow(() -> new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                            "The sale credited no " + target.share().party() + " share to this person"));
            if (lot.remainingAmount().lessThan(target.share().amount())) {
                throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                        "The " + target.share().party() + " share of this sale was already spent; it can not be refunded");
            }
            CreditLot reduced = lot.withRemaining(lot.remainingAmount().minus(target.share().amount()));
            changed.put(reduced.id(), reduced);
            saleLots = saleLots.stream().map(l -> l.id().equals(reduced.id()) ? reduced : l).toList();
        }
        return new ArrayList<>(changed.values());
    }

    /**
     * OFFLINE_SALE_HANDOVER: Dr SYS_CASH_RECEIVED[app] / Cr SYS_OFFLINE_SALES[app]. An agent hands the cash they collected for
     * sales to the organization. A system account has no floor, so the posting itself refuses more than the offline sales cash
     * still held (INSUFFICIENT_BALANCE). The collector and the reference are kept on the journal.
     */
    public JournalView offlineSaleHandover(CommandContext ctx, String collectorUserId, String appCode, Money amount, String reference,
                                           String note) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID held = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_OFFLINE_SALES, appCode), now);
            UUID received = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_CASH_RECEIVED, appCode), now);
            Ledger ledger = new Ledger(ctx, List.of(held, received), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            if (ledger.account(held).balance().lessThan(amount)) {
                throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                        "Only " + ledger.account(held).balance() + " of offline sales cash is held for " + appCode);
            }
            // The agent can hand over only what they collected themselves. Read after the account lock above, so two handovers of
            // the same application never both pass on the same figure.
            Money collectorHeld = journals.offlineSalesHeldBy(ctx.tenantId(), appCode, collectorUserId);
            if (collectorHeld.lessThan(amount)) {
                throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                        "This agent holds only " + (collectorHeld.isNegative() ? Money.ZERO : collectorHeld)
                                + " of offline sales cash for " + appCode);
            }
            ledger.debit(received, amount, appCode).credit(held, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.OFFLINE_SALE_HANDOVER, appCode, collectorUserId,
                    WalletDomainConstants.REFERENCE_OFFLINE_HANDOVER, reference, null, null, note,
                    Metadata.of(KEY_COLLECTOR_USER_ID, collectorUserId, KEY_NOTE, note == null ? "" : note)));
            return JournalView.of(journal, false);
        });
    }

    /**
     * The account a settled share is credited to: the app's revenue, tax payable or customer pool, unassigned shares when no party
     * is named, else the party's payable account ({@link #payableType}). A provider's share is credited through their dues by the
     * caller of a sale, so this answers DRIVER_EARNINGS for it.
     */
    private UUID saleTarget(CommandContext ctx, SaleLine share, String appCode, Instant now) {
        AccountType system = switch (share.partyType()) {
            case PLATFORM -> AccountType.SYS_APP_REVENUE;
            case TAX -> AccountType.SYS_TAX_PAYABLE;
            case CUSTOMER_POOL -> AccountType.SYS_CUSTOMER_POOL;
            default -> share.userId() == null ? AccountType.SYS_UNASSIGNED_SHARES : null;
        };
        return system != null
                ? accounts.ensure(AccountKey.system(ctx.tenantId(), system, appCode), now)
                : accounts.ensure(AccountKey.party(ctx.tenantId(), payableType(share.partyType()), share.userId()), now);
    }

    /** @return the payable account of a party type that names someone: wallet, agent or franchise earnings, provider earnings */
    static AccountType payableType(WalletCommands.SharePartyType type) {
        return switch (type) {
            case USER -> AccountType.CUSTOMER_WALLET;
            case AGENT -> AccountType.AGENT_EARNINGS;
            case FRANCHISE -> AccountType.FRANCHISE_EARNINGS;
            case PROVIDER -> AccountType.DRIVER_EARNINGS;
            case PLATFORM, TAX, CUSTOMER_POOL -> throw new IllegalArgumentException(type + " shares go to a system account");
        };
    }

    private record SaleTarget(SaleLine share, UUID account, boolean parked) {
    }

    /**
     * One checked share of a sale.
     *
     * @param party     the commission role, kept for the record (OWNER, AGENT, REFERRER ...)
     * @param userId    the party id (a user, agent or franchise id), null when only the role is known
     * @param amount    the share
     * @param partyType the kind of party, which decides the account
     */
    public record SaleLine(WalletCommands.SaleParty party, String userId, Money amount, WalletCommands.SharePartyType partyType) {

        /** A v1 share: a person's role goes to their wallet, exactly as before v2. */
        public SaleLine(WalletCommands.SaleParty party, String userId, Money amount) {
            this(party, userId, amount, SaleShares.legacyType(party));
        }

        /** @return true when the share names someone whose account waits for the money of a pending sale */
        boolean earns() {
            return userId != null && (partyType == WalletCommands.SharePartyType.USER || partyType == WalletCommands.SharePartyType.AGENT
                    || partyType == WalletCommands.SharePartyType.FRANCHISE || partyType == WalletCommands.SharePartyType.PROVIDER);
        }

        /** @return true when the share is spendable credits in a person's wallet (it gets a SALE_SHARE lot) */
        boolean spendable() {
            return userId != null && partyType == WalletCommands.SharePartyType.USER;
        }
    }

    /**
     * DRIVER_EARNINGS_TRANSFER: the one-time move, before payouts come from Wallet, of a driver's unspent wallet-ride earnings (their
     * open RIDE_EARNING lots) from the spendable wallet into DRIVER_EARNINGS: Dr CUSTOMER_WALLET / Cr DRIVER_DUES (what they owe,
     * recovered first) / Cr DRIVER_EARNINGS, per app. Credits of any other kind stay spendable. The lots are read under the wallet's
     * lock and emptied by the same journal (an ALLOCATED draw each), so the wallet balance and its lots stay equal.
     *
     * @return the journal, or empty when the driver has no unspent ride earnings
     */
    public Optional<JournalView> transferRideEarnings(CommandContext ctx, String driverUserId) {
        // the body answers null when there is nothing to move: no journal is written then
        return Optional.ofNullable(idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, driverUserId), now);
            DriverAccounts driver = driverAccounts(ctx, driverUserId, now);
            Ledger ledger = new Ledger(ctx, List.of(walletId, driver.earnings(), driver.dues()), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            List<CreditLot> rideLots = new ArrayList<>();
            for (int page = 0; ; page++) {
                List<CreditLot> batch = lots.openLotsOldestFirst(walletId, page, LOT_FETCH_BATCH);
                batch.stream().filter(l -> l.sourceType() == LotSourceType.RIDE_EARNING && l.remainingAmount().isPositive())
                        .forEach(rideLots::add);
                if (batch.size() < LOT_FETCH_BATCH) {
                    break;
                }
            }
            if (rideLots.isEmpty()) {
                return null;
            }
            Map<String, Money> byApp = new LinkedHashMap<>();
            rideLots.forEach(l -> byApp.merge(l.sourceAppCode(), l.remainingAmount(), Money::plus));
            Money total = Money.ZERO;
            Money recovered = Money.ZERO;
            for (Map.Entry<String, Money> app : byApp.entrySet()) {
                ledger.debit(walletId, app.getValue(), app.getKey());
                recovered = recovered.plus(creditShare(ledger, driver, app.getValue(), app.getKey()));
                total = total.plus(app.getValue());
            }
            String firstApp = byApp.keySet().iterator().next();
            Journal journal = ledger.post(new Spec(JournalType.DRIVER_EARNINGS_TRANSFER, firstApp, driverUserId,
                    WalletDomainConstants.REFERENCE_EARNINGS_TRANSFER, driverUserId, null, null, DRIVER_EARNINGS_TRANSFER_DESCRIPTION,
                    Metadata.of(KEY_DRIVER_USER_ID, driverUserId, KEY_DUES_RECOVERED, recovered.toString(),
                            KEY_TRANSFERRED_LOTS, rideLots.size(), KEY_SALE_GROSS, total.toString())));
            for (CreditLot lot : rideLots) {
                lots.updateLot(lot.withRemaining(Money.ZERO));
                lots.insertAllocation(new LotAllocation(UUID.randomUUID(), journal.id(), lot.id(), null, lot.remainingAmount(),
                        Money.ZERO, lot.sourceAppCode(), AllocationStatus.ALLOCATED, now));
            }
            return JournalView.of(journal, false);
        }));
    }

    /** A driver's earnings and dues accounts (created on first use). */
    private DriverAccounts driverAccounts(CommandContext ctx, String driverUserId, Instant now) {
        return new DriverAccounts(accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.DRIVER_EARNINGS, driverUserId), now),
                accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.DRIVER_DUES, driverUserId), now));
    }

    /**
     * Credits a driver's share: what they owe is recovered first (Cr DRIVER_DUES, up to the share), the rest goes to their earnings.
     * So a driver with dues never has earnings, and earnings are always what may be paid out.
     *
     * @return the dues recovered
     */
    private static Money creditShare(Ledger ledger, DriverAccounts driver, Money share, String appCode) {
        if (!share.isPositive()) {
            return Money.ZERO;
        }
        Money recovered = ledger.account(driver.dues()).balance().min(share);
        creditIfPositive(ledger, driver.dues(), recovered, appCode);
        creditIfPositive(ledger, driver.earnings(), share.minus(recovered), appCode);
        return recovered;
    }

    private static void creditIfPositive(Ledger ledger, UUID account, Money amount, String appCode) {
        if (amount.isPositive()) {
            ledger.credit(account, amount, appCode);
        }
    }

    private record DriverAccounts(UUID earnings, UUID dues) {
    }

    /** HOLD: Dr CUSTOMER_WALLET / Cr CUSTOMER_HELD, lots reserved (allocations HELD). The hold row is created too. */
    public JournalView openHold(CommandContext ctx, String userId, String appCode, Money amount, String referenceType,
                                String referenceId, Duration ttl) {
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID walletId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, userId), now);
            UUID heldId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_HELD, userId), now);
            Ledger ledger = new Ledger(ctx, List.of(walletId, heldId), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            ledger.debit(walletId, amount, appCode).credit(heldId, amount, appCode);
            Journal journal = ledger.post(new Spec(JournalType.HOLD, appCode, userId, referenceType, referenceId, null,
                    null, null, null));
            UUID holdId = UUID.randomUUID();
            holds.insert(new Hold(holdId, ctx.tenantId(), walletId, userId, appCode, referenceType, referenceId, amount,
                    Money.ZERO, HoldStatus.OPEN, now.plus(ttl), journal.id(), null, now));
            allocate(walletId, journal.id(), holdId, amount, appCode, AllocationStatus.HELD, now);
            return JournalView.of(journal, false);
        });
    }

    /**
     * HOLD_CAPTURE: Dr CUSTOMER_HELD captured / Cr SYS_APP_REVENUE[app]; the remainder Dr CUSTOMER_HELD /
     * Cr CUSTOMER_WALLET. The captured part of the reserved lots becomes ALLOCATED, the rest goes back to its lots.
     */
    public JournalView captureHold(CommandContext ctx, UUID holdId, Money amount) {
        Hold initial = requireHold(ctx.tenantId(), holdId);
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID walletId = initial.customerAccountId();
            UUID heldId = accounts.ensure(
                    AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_HELD, initial.userId()), now);
            UUID revenue = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, initial.appCode()), now);
            Ledger ledger = new Ledger(ctx, List.of(walletId, heldId, revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Hold hold = openHoldUnderLock(holdId);
            if (amount.greaterThan(hold.amount())) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "Capture amount exceeds the held amount " + hold.amount());
            }
            Money rest = hold.amount().minus(amount);
            String app = hold.appCode();
            ledger.debit(heldId, amount, app).credit(revenue, amount, app);
            if (rest.isPositive()) {
                ledger.debit(heldId, rest, app).credit(walletId, rest, app);
            }
            Journal journal = ledger.post(new Spec(JournalType.HOLD_CAPTURE, app, hold.userId(), hold.referenceType(),
                    hold.referenceId(), null, hold.holdJournalId(), null,
                    Metadata.of(KEY_HOLD_ID, hold.id().toString(), KEY_CAPTURED, amount.toString(),
                            KEY_RELEASED, rest.toString())));
            settleHeldAllocations(hold, journal.id(), amount, now);
            holds.update(hold.close(HoldStatus.CAPTURED, amount, journal.id()));
            return JournalView.of(journal, false);
        });
    }

    /** HOLD_RELEASE: Dr CUSTOMER_HELD / Cr CUSTOMER_WALLET; reserved lots restored. */
    public JournalView releaseHold(CommandContext ctx, UUID holdId) {
        Hold initial = requireHold(ctx.tenantId(), holdId);
        return idempotent(ctx, () -> release(ctx, initial, false));
    }

    /**
     * Releases an expired OPEN hold on behalf of the expiry job (idempotency key {@code EXPIRE:<holdId>}).
     *
     * @return the release journal, or empty when the hold is no longer open or not yet expired
     */
    public Optional<JournalView> expireHold(UUID holdId) {
        Optional<Hold> initial = holds.findById(holdId);
        if (initial.isEmpty() || initial.get().status() != HoldStatus.OPEN
                || initial.get().expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        Hold hold = initial.get();
        String key = WalletDomainConstants.EXPIRY_KEY_PREFIX + holdId;
        CommandContext ctx = CommandContext.system(hold.tenantId(), key, idempotency.hash(key), null);
        try {
            return Optional.ofNullable(idempotent(ctx, () -> release(ctx, hold, true)));
        } catch (WalletDomainException e) {
            if (e.errorCode() == WalletErrorCode.HOLD_NOT_OPEN) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private JournalView release(CommandContext ctx, Hold initial, boolean expiry) {
        Instant now = clock.instant();
        UUID walletId = initial.customerAccountId();
        UUID heldId = accounts.ensure(AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_HELD, initial.userId()), now);
        Ledger ledger = new Ledger(ctx, List.of(walletId, heldId), now);
        Optional<JournalView> replay = recheck(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        Hold hold = openHoldUnderLock(initial.id());
        ledger.debit(heldId, hold.amount(), hold.appCode()).credit(walletId, hold.amount(), hold.appCode());
        Journal journal = ledger.post(new Spec(JournalType.HOLD_RELEASE, hold.appCode(), hold.userId(),
                hold.referenceType(), hold.referenceId(), null, hold.holdJournalId(), null,
                Metadata.of(KEY_HOLD_ID, hold.id().toString(), KEY_EXPIRED, expiry)));
        settleHeldAllocations(hold, journal.id(), Money.ZERO, now);
        holds.update(hold.close(HoldStatus.RELEASED, Money.ZERO, journal.id()));
        return JournalView.of(journal, false);
    }

    /**
     * REFUND of a CONSUME or HOLD_CAPTURE: Dr SYS_APP_REVENUE[app] / Cr CUSTOMER_WALLET, capped at the consumed
     * amount minus earlier refunds. Restores the lots the original drew from (by allocation, latest first).
     */
    public JournalView refund(CommandContext ctx, UUID originalJournalId, Money amount, String reason) {
        Journal initial = journals.findById(originalJournalId)
                .filter(j -> j.tenantId().equals(ctx.tenantId()))
                .orElseThrow(() -> notFound("Journal"));
        if (initial.type() != JournalType.CONSUME && initial.type() != JournalType.HOLD_CAPTURE) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                    "Only CONSUME and HOLD_CAPTURE journals can be refunded");
        }
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID walletId = accounts.ensure(
                    AccountKey.party(ctx.tenantId(), AccountType.CUSTOMER_WALLET, initial.subjectUserId()), now);
            UUID revenue = accounts.ensure(
                    AccountKey.system(ctx.tenantId(), AccountType.SYS_APP_REVENUE, initial.appCode()), now);
            Ledger ledger = new Ledger(ctx, List.of(walletId, revenue), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Journal original = journals.findById(originalJournalId).orElseThrow(() -> notFound("Journal"));
            if (original.status() != JournalStatus.POSTED) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "A reversed journal can not be refunded");
            }
            Money consumed = journals.entries(original.id()).stream()
                    .filter(e -> e.accountId().equals(revenue) && e.direction() == Direction.CREDIT)
                    .map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
            Money refundable = consumed.minus(journals.sumRefunds(original.id()));
            if (amount.greaterThan(refundable)) {
                throw new WalletDomainException(WalletErrorCode.LIMIT_EXCEEDED,
                        "Refund exceeds the refundable amount " + refundable);
            }
            String app = original.appCode();
            ledger.debit(revenue, amount, app).credit(walletId, amount, app);
            Journal journal = ledger.post(new Spec(JournalType.REFUND, app, original.subjectUserId(),
                    original.referenceType(), original.referenceId(), null, original.id(), reason,
                    Metadata.of(KEY_REASON, reason, KEY_ORIGINAL_JOURNAL_ID, original.id().toString())));
            restoreForRefund(original.id(), amount, now);
            return JournalView.of(journal, false);
        });
    }

    // ------------------------------------------------------------------ admin corrections

    /**
     * ADJUSTMENT of a customer wallet, agent float or agent earnings against SYS_ADJUSTMENT. {@code CREDIT}
     * increases the holder's balance (a customer wallet gets a new lot); {@code DEBIT} decreases it (a customer
     * wallet is drawn FIFO).
     */
    public JournalView adjust(CommandContext ctx, UUID accountId, Direction direction, Money amount, String appCode,
                              String reason) {
        Account target = accounts.findById(accountId)
                .filter(a -> a.tenantId().equals(ctx.tenantId()))
                .orElseThrow(() -> notFound("Account"));
        if (target.accountType() != AccountType.CUSTOMER_WALLET && target.accountType() != AccountType.AGENT_FLOAT
                && target.accountType() != AccountType.AGENT_EARNINGS) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                    "Only customer wallets, agent floats and agent earnings can be adjusted");
        }
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            UUID adjustment = accounts.ensure(AccountKey.system(ctx.tenantId(), AccountType.SYS_ADJUSTMENT, null), now);
            Ledger ledger = new Ledger(ctx, List.of(accountId, adjustment), now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Account before = ledger.account(accountId);
            if (direction == Direction.CREDIT) {
                ledger.debit(adjustment, amount, appCode).credit(accountId, amount, appCode);
            } else {
                ledger.debit(accountId, amount, appCode).credit(adjustment, amount, appCode);
            }
            Map<String, Object> metadata = adminMetadata(reason, before, before.balanceAfter(direction, amount));
            metadata.put(KEY_ACCOUNT_ID, accountId.toString());
            metadata.put(KEY_DIRECTION, direction.name());
            Journal journal = ledger.post(new Spec(JournalType.ADJUSTMENT, appCode, target.ownerId(), null, null, null,
                    null, reason, metadata));
            if (target.accountType() == AccountType.CUSTOMER_WALLET) {
                if (direction == Direction.CREDIT) {
                    lots.insertLot(new CreditLot(UUID.randomUUID(), accountId, journal.id(), appCode,
                            LotSourceType.ADJUSTMENT, null, amount, amount, null, now));
                } else {
                    allocate(accountId, journal.id(), null, amount, appCode, AllocationStatus.ALLOCATED, now);
                }
            }
            return JournalView.of(journal, false);
        });
    }

    /**
     * REVERSAL: mirrors the original entries, restores lots and allocations and marks the original REVERSED. A
     * reversed CONSUME also reverses its commission. Refused for journals that are not reversible, are already
     * reversed, are a consume with refunds, or whose loaded credits were already spent.
     */
    public JournalView reverse(CommandContext ctx, UUID journalId, String reason) {
        Journal initial = journals.findById(journalId)
                .filter(j -> j.tenantId().equals(ctx.tenantId()))
                .orElseThrow(() -> notFound("Journal"));
        if (!initial.type().reversible()) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                    initial.type() + " journals can not be reversed");
        }
        List<LedgerEntry> entries = journals.entries(initial.id());
        Optional<Journal> commission = initial.type() == JournalType.CONSUME
                ? journals.findPostedByRelated(initial.id(), JournalType.AGENT_COMMISSION) : Optional.empty();
        List<LedgerEntry> commissionEntries = commission.map(c -> journals.entries(c.id())).orElse(List.of());
        Set<UUID> ids = new LinkedHashSet<>();
        entries.forEach(e -> ids.add(e.accountId()));
        commissionEntries.forEach(e -> ids.add(e.accountId()));
        return idempotent(ctx, () -> {
            Instant now = clock.instant();
            Ledger ledger = new Ledger(ctx, ids, now);
            Optional<JournalView> replay = recheck(ctx);
            if (replay.isPresent()) {
                return replay.get();
            }
            Journal original = journals.findById(journalId).orElseThrow(() -> notFound("Journal"));
            if (original.status() != JournalStatus.POSTED) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "Journal is already reversed");
            }
            if (original.type() == JournalType.CONSUME && journals.sumRefunds(original.id()).isPositive()) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "A consume with refunds can not be reversed; refund the rest instead");
            }
            if (original.type() == JournalType.SALE && !journals.findAllByRelated(original.id(), JournalType.SALE_REFUND).isEmpty()) {
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "A sale with refunds can not be reversed; refund the rest instead");
            }
            if (original.type() == JournalType.SALE && journals.findPostedByRelated(original.id(), JournalType.SALE_SETTLEMENT).isPresent()) {
                // its shares already moved on from the pending accounts the sale credited: mirroring the sale alone would not undo it
                throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                        "A sale settled after it waited for its money can not be reversed; refund it instead");
            }
            Journal reversal = reverseOne(ledger, original, entries, reason, ctx, now);
            if (original.type() == JournalType.SALE) {
                // a pending sale reversed by an administrator will never settle
                journals.moveSettlement(original.id(), SettlementStatus.PENDING, SettlementStatus.CANCELLED, now);
            }
            if (commission.isPresent()) {
                Journal storedCommission = journals.findById(commission.get().id()).orElseThrow();
                if (storedCommission.status() == JournalStatus.POSTED) {
                    String key = WalletDomainConstants.REVERSAL_KEY_PREFIX + storedCommission.id();
                    reverseOne(ledger, storedCommission, commissionEntries, reason,
                            CommandContext.system(ctx.tenantId(), key, idempotency.hash(key), ctx.correlationId()), now);
                }
            }
            return JournalView.of(reversal, false);
        });
    }

    private Journal reverseOne(Ledger ledger, Journal original, List<LedgerEntry> entries, String reason,
                               CommandContext ctx, Instant now) {
        for (LedgerEntry e : entries) {
            ledger.line(e.accountId(), e.direction().opposite(), e.amount(), e.appCode());
        }
        Journal reversal = ledger.post(new Spec(JournalType.REVERSAL, original.appCode(), original.subjectUserId(),
                original.referenceType(), original.referenceId(), original.id(), null, reason,
                Metadata.of(KEY_REASON, reason, KEY_ORIGINAL_JOURNAL_TYPE, original.type())), ctx);
        for (CreditLot lot : lots.lotsBySourceJournal(original.id())) {
            if (lot.remainingAmount().lessThan(lot.originalAmount())) {
                throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                        "Credits from this journal were already spent; it can not be reversed");
            }
            lots.updateLot(lot.withRemaining(Money.ZERO));
        }
        List<LotAllocation> drawn = lots.allocationsByJournal(original.id()).stream()
                .filter(a -> a.status() == AllocationStatus.ALLOCATED).toList();
        restoreLots(drawn.stream().collect(LinkedHashMap::new,
                (m, a) -> m.merge(a.lotId(), a.netAmount(), Money::plus), Map::putAll), now);
        drawn.forEach(a -> lots.updateAllocation(a.with(AllocationStatus.RELEASED, a.journalId(), a.amount())));
        journals.markReversed(original.id());
        return reversal;
    }

    // ------------------------------------------------------------------ lots

    private void allocate(UUID walletId, UUID journalId, UUID holdId, Money amount, String appCode,
                          AllocationStatus status, Instant now) {
        for (LotAllocator.Draw draw : allocator.drawFifo(openLotsCovering(walletId, amount), amount)) {
            lots.updateLot(draw.lot().withRemaining(draw.lot().remainingAmount().minus(draw.amount())));
            lots.insertAllocation(new LotAllocation(UUID.randomUUID(), journalId, draw.lot().id(), holdId,
                    draw.amount(), Money.ZERO, appCode, status, now));
        }
    }

    /**
     * The oldest open lots of a wallet, read a batch at a time and only until they cover {@code amount} (or there are
     * no more). The result is a prefix of the full oldest-first list that holds every lot a FIFO draw of
     * {@code amount} touches, so the draws are exactly those over the full list; when the lots fall short, every lot
     * is read and the draw fails as before. The wallet is locked and its lots are only changed after this returns,
     * so the pages cannot shift under the reads.
     */
    private List<CreditLot> openLotsCovering(UUID walletId, Money amount) {
        List<CreditLot> read = new ArrayList<>();
        Money covered = Money.ZERO;
        for (int page = 0; ; page++) {
            List<CreditLot> batch = lots.openLotsOldestFirst(walletId, page, LOT_FETCH_BATCH);
            for (CreditLot lot : batch) {
                read.add(lot);
                covered = covered.plus(lot.remainingAmount());
            }
            if (!covered.lessThan(amount) || batch.size() < LOT_FETCH_BATCH) {
                return read;
            }
        }
    }

    /**
     * Turns the HELD allocations of a hold into ALLOCATED (oldest first, up to {@code captured}) and gives the rest
     * back to the lots.
     */
    private void settleHeldAllocations(Hold hold, UUID closeJournalId, Money captured, Instant now) {
        Money left = captured;
        Map<UUID, Money> restore = new LinkedHashMap<>();
        for (LotAllocation held : lots.heldAllocations(hold.id())) {
            Money take = left.min(held.amount());
            left = left.minus(take);
            Money back = held.amount().minus(take);
            if (take.isPositive()) {
                lots.updateAllocation(held.with(AllocationStatus.ALLOCATED, closeJournalId, take));
                if (back.isPositive()) {
                    lots.insertAllocation(new LotAllocation(UUID.randomUUID(), closeJournalId, held.lotId(),
                            hold.id(), back, Money.ZERO, held.consumingAppCode(), AllocationStatus.RELEASED, now));
                }
            } else {
                lots.updateAllocation(held.with(AllocationStatus.RELEASED, held.journalId(), held.amount()));
            }
            if (back.isPositive()) {
                restore.merge(held.lotId(), back, Money::plus);
            }
        }
        restoreLots(restore, now);
    }

    private void restoreForRefund(UUID originalJournalId, Money amount, Instant now) {
        List<LotAllocation> consumed = new ArrayList<>(lots.allocationsByJournal(originalJournalId).stream()
                .filter(a -> a.status() == AllocationStatus.ALLOCATED).toList());
        java.util.Collections.reverse(consumed);
        Money left = amount;
        Map<UUID, Money> restore = new LinkedHashMap<>();
        for (LotAllocation a : consumed) {
            if (!left.isPositive()) {
                break;
            }
            Money give = left.min(a.netAmount());
            if (!give.isPositive()) {
                continue;
            }
            lots.updateAllocation(a.withRefunded(a.refundedAmount().plus(give)));
            restore.merge(a.lotId(), give, Money::plus);
            left = left.minus(give);
        }
        if (left.isPositive()) {
            throw new IllegalStateException("Refund could not be matched to lot allocations");
        }
        restoreLots(restore, now);
    }

    private void restoreLots(Map<UUID, Money> amountsByLot, Instant now) {
        if (amountsByLot.isEmpty()) {
            return;
        }
        Map<UUID, CreditLot> byId = lots.lotsByIds(amountsByLot.keySet());
        amountsByLot.forEach((lotId, amount) -> {
            CreditLot lot = byId.get(lotId);
            if (lot == null) {
                throw new IllegalStateException("Lot " + lotId + " is missing");
            }
            lots.updateLot(lot.withRemaining(lot.remainingAmount().plus(amount)));
        });
    }

    // ------------------------------------------------------------------ idempotency and holds

    /**
     * Runs a posting with replay semantics. The body runs in one transaction; it must lock its accounts and call
     * {@link #recheck(CommandContext)} before writing.
     */
    private JournalView idempotent(CommandContext ctx, Supplier<JournalView> body) {
        Optional<Journal> existing = journals.findByKey(ctx.tenantId(), ctx.scope(), ctx.idempotencyKey());
        if (existing.isPresent()) {
            return replay(existing.get(), ctx.requestHash());
        }
        try {
            return tx.execute(status -> body.get());
        } catch (RuntimeException e) {
            // a unique index refused the insert: Spring translates it, but a raw Hibernate one can surface untranslated
            if (e instanceof DataIntegrityViolationException || violates(e, WalletDomainConstants.DUPLICATE_KEY_MESSAGE)) {
                return resolveConstraintRace(ctx, e);
            }
            if (LockTimeouts.isLockTimeout(e)) {
                // the transaction was rolled back, nothing is posted; deliberately not retried here
                log.warn("wallet.posting.busy key-scope={} reason={}", ctx.scope(), e.getClass().getSimpleName());
                throw new WalletDomainException(WalletErrorCode.BUSY, BUSY_MESSAGE);
            }
            throw e;
        }
    }

    /** Answers a request that lost a race on a unique index: the winner's journal for the same key, else a stable 409. */
    private JournalView resolveConstraintRace(CommandContext ctx, RuntimeException e) {
        Optional<Journal> raced = journals.findByKey(ctx.tenantId(), ctx.scope(), ctx.idempotencyKey());
        if (raced.isPresent()) {
            log.info("wallet.posting.idempotent-race key-scope={} journal={}", ctx.scope(), raced.get().id());
            return replay(raced.get(), ctx.requestHash());
        }
        if (violates(e, WalletDomainConstants.UK_OPENING_BALANCE)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "An opening balance was already booked for this user and app");
        }
        if (violates(e, WalletDomainConstants.UK_REFUND_CREDIT)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This refund was already credited under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_RIDE_SALE)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This ride's sale was already booked under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_SALE)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This sale was already booked under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_EARNINGS_PAYOUT)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This payout was already booked under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_DRIVER_PAYOUT)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This payout was already booked under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_PROMOTION_CREDIT)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This promotion was already credited under another idempotency key");
        }
        if (violates(e, WalletDomainConstants.UK_FRANCHISE_AGENT_ALLOCATION)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "This agent's franchise allocation was already credited under another idempotency key");
        }
        throw e;
    }

    /** @return true when the database refused the change because of the named unique index */
    private static boolean violates(Throwable e, String constraint) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(constraint)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Lets a use case answer a retry before doing remote checks (so a retry still works while UAM is down).
     *
     * @return the replayed journal when the key was used already; IDEMPOTENCY_CONFLICT when for another request
     */
    public Optional<JournalView> findReplay(CommandContext ctx) {
        return journals.findByKey(ctx.tenantId(), ctx.scope(), ctx.idempotencyKey())
                .map(j -> replay(j, ctx.requestHash()));
    }

    /** Second idempotency check, made after the accounts are locked (sees journals committed meanwhile). */
    private Optional<JournalView> recheck(CommandContext ctx) {
        return journals.findByKey(ctx.tenantId(), ctx.scope(), ctx.idempotencyKey())
                .map(j -> replay(j, ctx.requestHash()));
    }

    private JournalView replay(Journal journal, String requestHash) {
        if (!journal.requestHash().equals(requestHash)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT,
                    "Idempotency-Key was already used for a different request");
        }
        return JournalView.of(journal, true);
    }

    private Hold requireHold(String tenantId, UUID holdId) {
        return holds.findById(holdId).filter(h -> h.tenantId().equals(tenantId))
                .orElseThrow(() -> notFound("Hold"));
    }

    /** Reads the hold after its wallet is locked (holds only change under that lock) and requires it OPEN. */
    private Hold openHoldUnderLock(UUID holdId) {
        Hold hold = holds.findById(holdId).orElseThrow(() -> notFound("Hold"));
        if (hold.status() != HoldStatus.OPEN) {
            throw new WalletDomainException(WalletErrorCode.HOLD_NOT_OPEN, "Hold is " + hold.status());
        }
        return hold;
    }

    private static Map<String, Object> adminMetadata(String reason, Account before, Money after) {
        return Metadata.of(KEY_REASON, reason, KEY_ACCOUNT_ID, before.id().toString(),
                KEY_BEFORE, Metadata.of(KEY_BALANCE, before.balance().toString()),
                KEY_AFTER, Metadata.of(KEY_BALANCE, after.toString()));
    }

    private static WalletDomainException notFound(String what) {
        return new WalletDomainException(WalletErrorCode.NOT_FOUND, what + " not found");
    }

    // ------------------------------------------------------------------ the ledger writer

    /** What a journal is about (the who/key part comes from the {@link CommandContext}). */
    private record Spec(JournalType type, String appCode, String subjectUserId, String referenceType,
                        String referenceId, UUID reversalOf, UUID related, String description,
                        Map<String, Object> metadata) {
    }

    private record Line(UUID accountId, Direction direction, Money amount, String appCode) {
    }

    /**
     * The accounts locked by one posting transaction plus the lines of the journal being built. Accounts are
     * locked once, in {@link AccountLockOrder} (party accounts by id, then system accounts by id), when the ledger is
     * opened; several journals (a consume and its commission) may then be posted against them.
     */
    private final class Ledger {
        private final CommandContext ctx;
        private final Instant now;
        private final Map<UUID, Account> locked = new HashMap<>();
        private final List<Line> lines = new ArrayList<>();

        Ledger(CommandContext ctx, Collection<UUID> accountIds, Instant now) {
            this.ctx = ctx;
            this.now = now;
            // Party accounts first, then the shared system accounts, each by id: one total order for every posting
            // type, so no two postings can deadlock (see AccountLockOrder for the argument).
            Set<UUID> distinct = new LinkedHashSet<>(accountIds);
            List<UUID> lockOrder = AccountLockOrder.order(distinct, accounts.systemAccountIds(distinct));
            for (Account account : accounts.lockAll(lockOrder)) {
                if (!account.tenantId().equals(ctx.tenantId())) {
                    throw notFound("Account");
                }
                locked.put(account.id(), account);
            }
        }

        Account account(UUID id) {
            Account account = locked.get(id);
            if (account == null) {
                throw new IllegalStateException("Account " + id + " was not locked by this posting");
            }
            return account;
        }

        Ledger debit(UUID accountId, Money amount, String appCode) {
            return line(accountId, Direction.DEBIT, amount, appCode);
        }

        Ledger credit(UUID accountId, Money amount, String appCode) {
            return line(accountId, Direction.CREDIT, amount, appCode);
        }

        Ledger line(UUID accountId, Direction direction, Money amount, String appCode) {
            amount.requirePositive();
            account(accountId);
            lines.add(new Line(accountId, direction, amount, appCode));
            return this;
        }

        Journal post(Spec spec) {
            return post(spec, ctx);
        }

        /** Validates and writes the journal built from the pending lines, then clears them. */
        Journal post(Spec spec, CommandContext context) {
            if (lines.size() < 2) {
                throw new IllegalStateException("A journal needs at least two entries");
            }
            Money debits = sum(Direction.DEBIT);
            Money credits = sum(Direction.CREDIT);
            if (!debits.equals(credits)) {
                throw new IllegalStateException("Unbalanced journal: debits " + debits + " credits " + credits);
            }
            if (spec.type().blockedWhenFrozen()) {
                for (Line line : lines) {
                    Account account = account(line.accountId());
                    if (!account.isSystem() && account.status() != AccountStatus.ACTIVE) {
                        throw new WalletDomainException(WalletErrorCode.ACCOUNT_FROZEN,
                                "Account " + account.accountNo() + " is " + account.status());
                    }
                }
            }
            UUID journalId = UUID.randomUUID();
            Map<UUID, Account> working = new LinkedHashMap<>();
            List<LedgerEntry> entries = new ArrayList<>();
            for (Line line : lines) {
                Account current = working.getOrDefault(line.accountId(), account(line.accountId()));
                Money after = current.balanceAfter(line.direction(), line.amount());
                working.put(line.accountId(), current.withBalance(after, now));
                entries.add(new LedgerEntry(UUID.randomUUID(), journalId, line.accountId(), line.direction(),
                        line.amount(), line.appCode(), after, now));
            }
            for (Account changed : working.values()) {
                changed.floor().ifPresent(floor -> {
                    if (changed.balance().lessThan(floor)) {
                        if (spec.type().partnerFloat() && changed.accountType() == AccountType.AGENT_FLOAT) {
                            throw new WalletDomainException(WalletErrorCode.FLOAT_LIMIT_EXCEEDED,
                                    "Float plus credit limit is too low for this amount");
                        }
                        throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                                changed.accountType() == AccountType.AGENT_FLOAT
                                        ? "Agent float plus credit limit is too low"
                                        : "Insufficient balance");
                    }
                });
            }
            Journal journal = new Journal(journalId, context.tenantId(), spec.type(), context.scope(),
                    context.idempotencyKey(), context.requestHash(), spec.appCode(), context.initiatedByUserId(),
                    context.initiatedByRole(), spec.subjectUserId(), spec.referenceType(), spec.referenceId(),
                    JournalStatus.POSTED, spec.reversalOf(), spec.related(), context.correlationId(),
                    spec.description(), spec.metadata(), debits, now);
            journals.insert(journal, entries);
            for (Account changed : working.values()) {
                accounts.update(changed);
                locked.put(changed.id(), changed);
            }
            outbox.append(journalPosted(journal));
            lines.clear();
            return journal;
        }

        private Money sum(Direction direction) {
            return lines.stream().filter(l -> l.direction() == direction).map(Line::amount)
                    .reduce(Money.ZERO, Money::plus);
        }
    }

    /** An amount of an event payload: {code, value} in the ledger currency (money stage 3). */
    private static Map<String, Object> wireAmount(Money amount) {
        MoneyAmount wire = ViewFormat.amount(amount);
        return Map.of(MoneyConstants.FIELD_CODE, wire.code(), MoneyConstants.FIELD_VALUE, wire.value());
    }

    private static OutboxEvent journalPosted(Journal j) {
        Map<String, Object> payload = Metadata.of(
                KEY_SOURCE_SERVICE, SOURCE_SERVICE,
                KEY_EVENT_CODE, j.type(),
                KEY_JOURNAL_ID, j.id().toString(),
                KEY_JOURNAL_TYPE, j.type(),
                KEY_STATUS, j.status(),
                KEY_APP_CODE, j.appCode(),
                KEY_SUBJECT_USER_ID, j.subjectUserId(),
                KEY_INITIATED_BY_USER_ID, j.initiatedByUserId(),
                KEY_INITIATED_BY_ROLE, j.initiatedByRole(),
                KEY_TOTAL_AMOUNT, wireAmount(j.totalAmount()),
                KEY_REFERENCE_TYPE, j.referenceType(),
                KEY_REFERENCE_ID, j.referenceId(),
                KEY_REVERSAL_OF, j.reversalOfJournalId() == null ? null : j.reversalOfJournalId().toString(),
                KEY_POSTED_AT, j.postedAt().toString(),
                KEY_CORRELATION_ID, j.correlationId());
        String key = j.subjectUserId() != null ? j.subjectUserId() : j.id().toString();
        return new OutboxEvent(UUID.randomUUID(), EVENT_JOURNAL_POSTED, j.id().toString(), key, payload, j.postedAt());
    }
}
