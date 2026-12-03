package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.LotSourceType;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * OPENING_BALANCE (another system carries a balance over) and REFUND_CREDIT (a refund of a payment taken outside the
 * wallet): double entry against their own system accounts, new lots, idempotency, organization separation, input and
 * app rules, and reversal by an admin.
 */
class OpeningBalanceAndRefundCreditTest {

    private static final String TENANT_A = "org-a";
    private static final String TENANT_B = "org-b";
    private static final String APP = "BESTRIDE_RIDER_APP";
    private static final String USER = "cust-1";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-02T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final AppPolicy policy = mock(AppPolicy.class);
    private PostingService posting;
    private InternalWalletUseCase useCase;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
        WalletSettings settings = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1000"),
                Duration.ofMinutes(30), Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        useCase = new InternalWalletUseCase(posting, ports.holds, ports.links, policy, new IdempotencyService(),
                settings, clock, mock(PlatformTransactionManager.class));
    }

    private static CallerIdentity service(String tenant) {
        return new CallerIdentity("rider-payment-service", null, List.of(), null, tenant, true);
    }

    private static WalletCommands.OpeningBalance opening(String user, String amount, String ref) {
        return new WalletCommands.OpeningBalance(user, APP, TestAmounts.dec(amount), "PAYMENT_SERVICE", ref);
    }

    private static WalletCommands.RefundCredit refundCredit(String user, String amount, String refundId) {
        return new WalletCommands.RefundCredit(user, APP, TestAmounts.dec(amount), "pay-1", refundId);
    }

    private Account account(String tenant, AccountType type, String ownerOrNull) {
        AccountKey key = ownerOrNull == null ? AccountKey.system(tenant, type, APP) : AccountKey.party(tenant, type, ownerOrNull);
        return ports.accounts.find(key).orElseThrow();
    }

    private Money wallet(String tenant, String user) {
        return ports.accounts.find(AccountKey.party(tenant, AccountType.CUSTOMER_WALLET, user))
                .map(Account::balance).orElse(Money.ZERO);
    }

    /** The invariants of the whole ledger: every journal balances, and every cached balance equals its entries. */
    private void assertLedgerBalances() {
        ports.journalsById.keySet().forEach(id -> {
            List<LedgerEntry> entries = ports.journals.entries(id);
            Money debits = entries.stream().filter(e -> e.direction() == Direction.DEBIT).map(LedgerEntry::amount)
                    .reduce(Money.ZERO, Money::plus);
            Money credits = entries.stream().filter(e -> e.direction() == Direction.CREDIT).map(LedgerEntry::amount)
                    .reduce(Money.ZERO, Money::plus);
            assertThat(debits).as("journal %s", id).isEqualTo(credits);
            assertThat(ports.journalsById.get(id).totalAmount()).isEqualTo(debits);
        });
        ports.accountsById.values().forEach(a -> {
            Money net = ports.entriesByJournal.values().stream().flatMap(List::stream)
                    .filter(e -> e.accountId().equals(a.id()))
                    .map(e -> e.direction() == a.normalSide() ? e.amount() : Money.ZERO.minus(e.amount()))
                    .reduce(Money.ZERO, Money::plus);
            assertThat(a.balance()).as("balance of %s", a.accountNo()).isEqualTo(net);
        });
    }

    // ---- opening balance ----

    @Test
    void openingBalanceDebitsItsClearingAccountAndCreditsTheWalletWithANewLot() {
        JournalView view = useCase.openingBalance(service(TENANT_A), "acct-1", "corr", opening(USER, "250.50", "acct-1"));

        assertThat(view.journalType()).isEqualTo("OPENING_BALANCE");
        assertThat(view.replayed()).isFalse();
        assertThat(view.initiatedByRole()).isEqualTo("SERVICE");
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("250.50"));
        assertThat(account(TENANT_A, AccountType.SYS_OPENING_BALANCE, null).balance()).isEqualTo(Money.of("250.50"));
        List<LedgerEntry> entries = ports.journals.entries(UUID.fromString(view.journalId()));
        assertThat(entries).extracting(LedgerEntry::direction).containsExactlyInAnyOrder(Direction.DEBIT, Direction.CREDIT);
        assertThat(ports.journalsById.get(UUID.fromString(view.journalId())))
                .satisfies(j -> {
                    assertThat(j.referenceType()).isEqualTo("PAYMENT_SERVICE");
                    assertThat(j.referenceId()).isEqualTo("acct-1");
                    assertThat(j.subjectUserId()).isEqualTo(USER);
                    assertThat(j.tenantId()).isEqualTo(TENANT_A);
                });
        List<CreditLot> lots = ports.lots.openLotsOldestFirst(account(TENANT_A, AccountType.CUSTOMER_WALLET, USER).id(), 0, 1000);
        assertThat(lots).singleElement().satisfies(l -> {
            assertThat(l.sourceType()).isEqualTo(LotSourceType.OPENING_BALANCE);
            assertThat(l.remainingAmount()).isEqualTo(Money.of("250.50"));
        });
        verify(policy).requireEnabled(APP);
        assertLedgerBalances();
    }

    @Test
    void aRetryWithTheSameKeyReturnsTheFirstJournalAndPostsNothingMore() {
        JournalView first = useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));
        int journals = ports.journalsById.size();

        JournalView again = useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));

        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(again.replayed()).isTrue();
        assertThat(ports.journalsById).hasSize(journals);
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("100"));
        assertLedgerBalances();
    }

    @Test
    void theSameKeyForADifferentAmountIsAConflict() {
        useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));

        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "999", "acct-1")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("100"));
    }

    @Test
    void aSecondOpeningBalanceForTheSameUserAndAppUnderAnotherKeyIsRefused() {
        useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));

        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "acct-2", "c", opening(USER, "100", "acct-2")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));

        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("100"));
        assertThat(ports.journalsById).hasSize(1);
        assertLedgerBalances();
    }

    @Test
    void organizationsAreSeparate_sameUserIdSameKeyInAnotherOrganizationIsItsOwnBalance() {
        useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));
        useCase.openingBalance(service(TENANT_B), "acct-1", "c", opening(USER, "40", "acct-1"));

        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("100"));
        assertThat(wallet(TENANT_B, USER)).isEqualTo(Money.of("40"));
        assertThat(account(TENANT_A, AccountType.SYS_OPENING_BALANCE, null).id())
                .isNotEqualTo(account(TENANT_B, AccountType.SYS_OPENING_BALANCE, null).id());
        assertThat(ports.journalsById.values()).extracting(j -> j.tenantId()).containsExactlyInAnyOrder(TENANT_A, TENANT_B);
        assertLedgerBalances();
    }

    @Test
    void amountsThatAreNotPositiveAreRefusedBeforeAnythingIsPosted() {
        // a value that is not a number is refused at the web edge (WireAmountTest); blank arrives as a missing amount
        for (String bad : new String[]{"0", "0.00", "-5", "0.001", " "}) {
            assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "k-" + bad, "c", opening(USER, bad, "r")))
                    .as(bad).isInstanceOf(WalletDomainException.class);
        }
        assertThat(ports.journalsById).isEmpty();
        verifyNoInteractions(policy);
    }

    @Test
    void aKeyAndEveryFieldAreRequired() {
        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), null, "c", opening(USER, "1", "r")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "k", "c", opening(" ", "1", "r")))
                .hasMessageContaining("userId");
        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "k", "c", opening(USER, "1", null)))
                .hasMessageContaining("sourceRef");
        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "k", "c",
                new WalletCommands.OpeningBalance(USER, APP, new BigDecimal("1"), "", "r"))).hasMessageContaining("sourceSystem");
        assertThat(ports.journalsById).isEmpty();
    }

    @Test
    void aDisabledAppIsRefused_andNothingIsPosted() {
        doThrow(new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "off")).when(policy).requireEnabled(any());

        assertThatThrownBy(() -> useCase.openingBalance(service(TENANT_A), "k", "c", opening(USER, "10", "r")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.APP_NOT_ENABLED));

        assertThat(ports.journalsById).isEmpty();
        assertThat(ports.accountsById).isEmpty();
    }

    @Test
    void anAdminReversalTakesItBackExactly_andFreesTheSlotForACorrectedAmount() {
        JournalView view = useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));
        CommandContext admin = new CommandContext(TENANT_A, "admin-1", "ADMIN", "admin-1", "rev-1", "h", "c");

        JournalView reversal = posting.reverse(admin, UUID.fromString(view.journalId()), "wrong amount");

        assertThat(reversal.journalType()).isEqualTo("REVERSAL");
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.ZERO);
        assertThat(account(TENANT_A, AccountType.SYS_OPENING_BALANCE, null).balance()).isEqualTo(Money.ZERO);
        useCase.openingBalance(service(TENANT_A), "acct-1-fixed", "c", opening(USER, "90", "acct-1"));
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("90"));
        assertLedgerBalances();
    }

    @Test
    void anOpeningBalanceCanBeSpentAfterwards() {
        useCase.openingBalance(service(TENANT_A), "acct-1", "c", opening(USER, "100", "acct-1"));
        CommandContext ctx = CommandContext.of(service(TENANT_A), "consume-1", "h", "c");

        posting.consume(ctx, USER, APP, Money.of("30"), "RIDE", "r1", null);

        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("70"));
        assertLedgerBalances();
    }

    @Test
    void theOpeningBalanceJournalTypeIsReversibleAndPostsToFrozenAccounts() {
        assertThat(JournalType.OPENING_BALANCE.reversible()).isTrue();
        assertThat(JournalType.OPENING_BALANCE.blockedWhenFrozen()).isFalse();
        assertThat(JournalType.REFUND_CREDIT.reversible()).isTrue();
        assertThat(JournalType.REFUND_CREDIT.blockedWhenFrozen()).isFalse();
    }

    // ---- refund credit ----

    @Test
    void refundCreditDebitsItsClearingAccountAndCreditsTheWallet_oneLotPerRefund() {
        JournalView view = useCase.refundCredit(service(TENANT_A), "refund-1", "c", refundCredit(USER, "75", "refund-1"));

        assertThat(view.journalType()).isEqualTo("REFUND_CREDIT");
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("75"));
        assertThat(account(TENANT_A, AccountType.SYS_REFUND_CLEARING, null).balance()).isEqualTo(Money.of("75"));
        assertThat(ports.journalsById.get(UUID.fromString(view.journalId()))).satisfies(j -> {
            assertThat(j.referenceType()).isEqualTo("REFUND");
            assertThat(j.referenceId()).isEqualTo("refund-1");
            assertThat(j.metadata()).containsEntry("paymentId", "pay-1").containsEntry("refundId", "refund-1");
        });
        assertThat(ports.lots.openLotsOldestFirst(account(TENANT_A, AccountType.CUSTOMER_WALLET, USER).id(), 0, 1000))
                .singleElement().satisfies(l -> assertThat(l.sourceType()).isEqualTo(LotSourceType.REFUND_CREDIT));
        assertLedgerBalances();
    }

    @Test
    void refundCreditIsIdempotentOnTheKey_andAConflictForAChangedRequest() {
        JournalView first = useCase.refundCredit(service(TENANT_A), "refund-1", "c", refundCredit(USER, "75", "refund-1"));

        JournalView again = useCase.refundCredit(service(TENANT_A), "refund-1", "c", refundCredit(USER, "75", "refund-1"));
        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(again.replayed()).isTrue();
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("75"));

        assertThatThrownBy(() -> useCase.refundCredit(service(TENANT_A), "refund-1", "c", refundCredit(USER, "80", "refund-1")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("75"));
    }

    @Test
    void refundCreditRefusesBadInputAndDisabledApps_andIsNotGatedByThePurchaseSwitch() {
        assertThatThrownBy(() -> useCase.refundCredit(service(TENANT_A), "k", "c", refundCredit(USER, "0", "r")))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> useCase.refundCredit(service(TENANT_A), "k", "c", refundCredit(USER, "5", " ")))
                .hasMessageContaining("refundId");
        assertThatThrownBy(() -> useCase.refundCredit(service(TENANT_A), null, "c", refundCredit(USER, "5", "r")))
                .isInstanceOf(WalletDomainException.class);
        assertThat(ports.journalsById).isEmpty();

        doThrow(new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "off")).when(policy).requireEnabled(any());
        assertThatThrownBy(() -> useCase.refundCredit(service(TENANT_A), "k", "c", refundCredit(USER, "5", "r")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.APP_NOT_ENABLED));
        assertThat(ports.journalsById).isEmpty();
    }

    @Test
    void refundCreditsOfTwoOrganizationsStayApart() {
        useCase.refundCredit(service(TENANT_A), "refund-1", "c", refundCredit(USER, "75", "refund-1"));
        useCase.refundCredit(service(TENANT_B), "refund-1", "c", refundCredit(USER, "20", "refund-1"));

        assertThat(wallet(TENANT_A, USER)).isEqualTo(Money.of("75"));
        assertThat(wallet(TENANT_B, USER)).isEqualTo(Money.of("20"));
        assertLedgerBalances();
    }
}
