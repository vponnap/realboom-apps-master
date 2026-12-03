package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.PartnerFloatSummary;
import com.railcab.wallet.domain.FloatNotificationCodes;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.StatementCategory;
import com.railcab.wallet.domain.port.FloatNotifier;
import com.railcab.wallet.domain.port.UserDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Partner float: debit, credit, settlement and top-up against the AGENT_FLOAT account with a credit limit. Covers the limit
 * boundary, available-balance maths, idempotent replay, frozen floats, organization separation, the alert threshold and the
 * once-per-crossing notification.
 */
class PartnerFloatUseCaseTest {

    private static final String TENANT_A = "org-a";
    private static final String TENANT_B = "org-b";
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";
    private static final String PARTNER = "partner-1";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-04T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final AppPolicy policy = mock(AppPolicy.class);
    private final FloatNotifier notifier = mock(FloatNotifier.class);
    private final UserDirectory directory = mock(UserDirectory.class);
    private PartnerFloatUseCase floats;
    private int keySeq;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        PostingService posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, tm);
        floats = new PartnerFloatUseCase(posting, ports.accounts, ports.floatTerms, ports.journals, notifier, policy,
                new IdempotencyService(), directory, new AdminAuditRecorder(ports.outbox, clock), clock, tm);
    }

    private static CallerIdentity service(String tenant) {
        return new CallerIdentity("SERVICE:rider-franchise-service", null, List.of(), null, tenant, true);
    }

    private static CallerIdentity admin(String tenant) {
        return new CallerIdentity("admin-1", "ADMIN", List.of("ADMIN"), null, tenant, false);
    }

    private String key() {
        return "k-" + (++keySeq);
    }

    private static WalletCommands.PartnerFloatMove move(String user, String amount, String ref) {
        return new WalletCommands.PartnerFloatMove(user, APP, TestAmounts.dec(amount), "FRANCHISE_SALE", ref, "sale " + ref);
    }

    private JournalView topUp(String tenant, String user, String amount) {
        return floats.topUp(service(tenant), key(), "corr", move(user, amount, "top-" + keySeq));
    }

    private Account floatOf(String tenant, String user) {
        return ports.accounts.find(AccountKey.party(tenant, AccountType.AGENT_FLOAT, user)).orElseThrow();
    }

    private void setLimit(String tenant, String user, String limit) {
        Account a = floatOf(tenant, user);
        ports.accountsById.put(a.id(), a.withCreditLimit(Money.of(limit), clock.instant()));
    }

    private void setStatus(String tenant, String user, AccountStatus status) {
        Account a = floatOf(tenant, user);
        ports.accountsById.put(a.id(), a.withStatus(status, clock.instant()));
    }

    private void assertLedgerBalances() {
        ports.journalsById.keySet().forEach(id -> {
            List<LedgerEntry> entries = ports.journals.entries(id);
            Money debits = entries.stream().filter(e -> e.direction() == Direction.DEBIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
            Money credits = entries.stream().filter(e -> e.direction() == Direction.CREDIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
            assertThat(debits).as("journal %s", id).isEqualTo(credits);
        });
    }

    // ------------------------------------------------------------------ credit limit and available balance

    @Test
    void availableIsBalancePlusCreditLimitAndCreditUsedIsTheOverdraft() {
        topUp(TENANT_A, PARTNER, "100");
        setLimit(TENANT_A, PARTNER, "500");

        PartnerFloatSummary before = floats.summary(TENANT_A, PARTNER);
        assertThat(before.balance().value()).isEqualByComparingTo("100.00");
        assertThat(before.creditLimit().value()).isEqualByComparingTo("500.00");
        assertThat(before.available().value()).isEqualByComparingTo("600.00");
        assertThat(before.creditUsed().value()).isEqualByComparingTo("0.00");

        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "250", "sale-1"));

        PartnerFloatSummary after = floats.summary(TENANT_A, PARTNER);
        assertThat(after.balance().value()).isEqualByComparingTo("-150.00");
        assertThat(after.available().value()).isEqualByComparingTo("350.00");
        assertThat(after.creditUsed().value()).isEqualByComparingTo("150.00");
        assertLedgerBalances();
    }

    @Test
    void aHolderWithoutAFloatSeesZerosAndNoAccount() {
        PartnerFloatSummary none = floats.summary(TENANT_A, "nobody");
        assertThat(none.accountId()).isNull();
        assertThat(none.available().value()).isEqualByComparingTo("0.00");
        assertThat(none.status()).isEqualTo("ACTIVE");
        assertThat(none.alertThreshold()).isNull();
    }

    @Test
    void aDebitUpToExactlyMinusTheCreditLimitIsPostedAndOneCentMoreIsRefused() {
        topUp(TENANT_A, PARTNER, "100");
        setLimit(TENANT_A, PARTNER, "50");

        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "150", "sale-1"));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("-50"));
        int journalsAtLimit = ports.journalsById.size();

        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "0.01", "sale-2")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.FLOAT_LIMIT_EXCEEDED));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("-50"));
        assertThat(ports.journalsById).hasSize(journalsAtLimit);
        assertLedgerBalances();
    }

    @Test
    void aRefusedDebitSendsALimitExceededNoticeAndDoesNotChangeTheBalance() {
        topUp(TENANT_A, PARTNER, "10");
        setLimit(TENANT_A, PARTNER, "5");

        assertThatThrownBy(() -> floats.debit(service(TENANT_A), "refused-1", "corr-9", move(PARTNER, "100", "sale-9")))
                .isInstanceOf(WalletDomainException.class);

        ArgumentCaptor<FloatNotifier.FloatNotice> notice = ArgumentCaptor.forClass(FloatNotifier.FloatNotice.class);
        verify(notifier).notifyHolder(notice.capture());
        assertThat(notice.getValue().eventCode()).isEqualTo(FloatNotificationCodes.LIMIT_EXCEEDED);
        assertThat(notice.getValue().userId()).isEqualTo(PARTNER);
        assertThat(notice.getValue().tenantId()).isEqualTo(TENANT_A);
        assertThat(notice.getValue().correlationId()).isEqualTo("corr-9");
        assertThat(notice.getValue().attemptedAmount()).isEqualTo(Money.of("100"));
        assertThat(notice.getValue().messageKey()).contains("refused-1");
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("10"));
    }

    @Test
    void aDebitWithNoCreditLimitCannotGoBelowZero() {
        topUp(TENANT_A, PARTNER, "20");
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "20.01", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.FLOAT_LIMIT_EXCEEDED));
        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "20", "sale-2"));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.ZERO);
    }

    // ------------------------------------------------------------------ idempotency

    @Test
    void sameKeyAndBodyReplaysTheFirstJournalWithoutPostingAgainOrNotifyingAgain() {
        topUp(TENANT_A, PARTNER, "100");
        floats.setAlertThreshold(admin(TENANT_A), "corr", new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("90"), "watch"));

        JournalView first = floats.debit(service(TENANT_A), "same-key", "corr", move(PARTNER, "30", "sale-1"));
        JournalView again = floats.debit(service(TENANT_A), "same-key", "corr", move(PARTNER, "30", "sale-1"));

        assertThat(first.replayed()).isFalse();
        assertThat(again.replayed()).isTrue();
        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("70"));
        verify(notifier, times(1)).notifyHolder(any());
    }

    @Test
    void sameKeyWithAnotherAmountIsAnIdempotencyConflict() {
        topUp(TENANT_A, PARTNER, "100");
        floats.debit(service(TENANT_A), "same-key", "corr", move(PARTNER, "30", "sale-1"));
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), "same-key", "corr", move(PARTNER, "31", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("70"));
    }

    @Test
    void aPostingWithoutAnIdempotencyKeyIsRefused() {
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), " ", "corr", move(PARTNER, "1", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
    }

    // ------------------------------------------------------------------ frozen and closed

    @Test
    void aFrozenFloatRefusesDebitsAndCredits() {
        topUp(TENANT_A, PARTNER, "100");
        setStatus(TENANT_A, PARTNER, AccountStatus.FROZEN);

        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "10", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.ACCOUNT_FROZEN));
        assertThatThrownBy(() -> floats.credit(service(TENANT_A), key(), "corr", move(PARTNER, "10", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.ACCOUNT_FROZEN));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("100"));
    }

    @Test
    void aClosedFloatRefusesDebits() {
        topUp(TENANT_A, PARTNER, "100");
        setStatus(TENANT_A, PARTNER, AccountStatus.CLOSED);
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "10", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.ACCOUNT_FROZEN));
    }

    // ------------------------------------------------------------------ credit and settlement

    @Test
    void creditGivesTheAmountBackAgainstTheAppRevenue() {
        topUp(TENANT_A, PARTNER, "100");
        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "40", "sale-1"));
        JournalView credit = floats.credit(service(TENANT_A), key(), "corr", move(PARTNER, "15", "sale-1"));

        assertThat(credit.journalType()).isEqualTo(JournalType.PARTNER_FLOAT_CREDIT.name());
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("75"));
        Account revenue = ports.accounts.find(AccountKey.system(TENANT_A, AccountType.SYS_APP_REVENUE, APP)).orElseThrow();
        assertThat(revenue.balance()).isEqualTo(Money.of("25"));
        assertLedgerBalances();
    }

    @Test
    void settlementDebitObeysTheLimitAndSettlementCreditBuildsTheFloat() {
        topUp(TENANT_A, PARTNER, "100");
        JournalView debit = floats.settlement(service(TENANT_A), key(), "corr", new WalletCommands.PartnerFloatSettlement(
                PARTNER, APP, new BigDecimal("60"), "DEBIT", "SETTLEMENT", "s-1", "monthly"));
        assertThat(debit.journalType()).isEqualTo(JournalType.PARTNER_FLOAT_SETTLEMENT.name());
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("40"));

        assertThatThrownBy(() -> floats.settlement(service(TENANT_A), key(), "corr", new WalletCommands.PartnerFloatSettlement(
                PARTNER, APP, new BigDecimal("40.01"), "DEBIT", "SETTLEMENT", "s-2", "too much")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.FLOAT_LIMIT_EXCEEDED));

        floats.settlement(service(TENANT_A), key(), "corr", new WalletCommands.PartnerFloatSettlement(
                PARTNER, APP, new BigDecimal("25"), "CREDIT", "SETTLEMENT", "s-3", "payout"));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("65"));
        assertLedgerBalances();
    }

    @Test
    void adminSettlementNeedsAReasonAndAMemberOfTheOrganization() {
        topUp(TENANT_A, PARTNER, "100");
        assertThatThrownBy(() -> floats.adminSettlement(admin(TENANT_A), key(), "corr",
                new WalletCommands.PartnerFloatSettlement(PARTNER, APP, new BigDecimal("10"), "DEBIT", null, null, " ")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));

        when(directory.notInOrganization(TENANT_A, List.of("outsider"))).thenReturn(java.util.Set.of("outsider"));
        assertThatThrownBy(() -> floats.adminSettlement(admin(TENANT_A), key(), "corr",
                new WalletCommands.PartnerFloatSettlement("outsider", APP, new BigDecimal("10"), "DEBIT", null, null, "why")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.CUSTOMER_NOT_FOUND));

        JournalView ok = floats.adminSettlement(admin(TENANT_A), key(), "corr",
                new WalletCommands.PartnerFloatSettlement(PARTNER, APP, new BigDecimal("10"), "DEBIT", null, null, "month end"));
        assertThat(ok.description()).isEqualTo("month end");
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("90"));
    }

    @Test
    void inputsAreValidated() {
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "0", "sale-1")))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> floats.debit(service(TENANT_A), key(), "corr", move(" ", "5", "sale-1")))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> floats.settlement(service(TENANT_A), key(), "corr", new WalletCommands.PartnerFloatSettlement(
                PARTNER, APP, new BigDecimal("5"), "SIDEWAYS", "S", "1", null)))
                .isInstanceOf(WalletDomainException.class);
        assertThat(ports.journalsById).isEmpty();
    }

    // ------------------------------------------------------------------ organizations

    @Test
    void floatsOfAnotherOrganizationAreInvisibleAndTheirLimitsDoNotApply() {
        topUp(TENANT_A, PARTNER, "100");
        setLimit(TENANT_A, PARTNER, "1000");
        floats.setAlertThreshold(admin(TENANT_A), "corr", new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("500"), "watch"));

        PartnerFloatSummary seenByB = floats.summary(TENANT_B, PARTNER);
        assertThat(seenByB.accountId()).isNull();
        assertThat(seenByB.available().value()).isEqualByComparingTo("0.00");
        assertThat(floats.belowAlert(TENANT_B, new WalletQueryService.Paging(0, 20)).content()).isEmpty();
        assertThat(floats.belowAlert(TENANT_A, new WalletQueryService.Paging(0, 20)).content()).hasSize(1);

        assertThatThrownBy(() -> floats.debit(service(TENANT_B), key(), "corr", move(PARTNER, "1", "sale-1")))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.FLOAT_LIMIT_EXCEEDED));
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("100"));
    }

    // ------------------------------------------------------------------ alert threshold

    @Test
    void oneLowBalanceNoticeIsSentWhenThePostingCrossesTheThresholdNotForEveryPostingBelowIt() {
        topUp(TENANT_A, PARTNER, "100");
        floats.setAlertThreshold(admin(TENANT_A), "corr", new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("50"), "min float"));

        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "30", "sale-1"));
        verify(notifier, never()).notifyHolder(any());

        floats.debit(service(TENANT_A), key(), "corr-2", move(PARTNER, "30", "sale-2"));
        ArgumentCaptor<FloatNotifier.FloatNotice> notice = ArgumentCaptor.forClass(FloatNotifier.FloatNotice.class);
        verify(notifier, times(1)).notifyHolder(notice.capture());
        assertThat(notice.getValue().eventCode()).isEqualTo(FloatNotificationCodes.LOW_BALANCE);
        assertThat(notice.getValue().balance()).isEqualTo(Money.of("40"));
        assertThat(notice.getValue().threshold()).isEqualTo(Money.of("50"));
        assertThat(notice.getValue().userId()).isEqualTo(PARTNER);
        assertThat(notice.getValue().correlationId()).isEqualTo("corr-2");

        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "10", "sale-3"));
        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "10", "sale-4"));
        verify(notifier, times(1)).notifyHolder(any());

        // back above the threshold, then below it again: a second crossing, a second notice
        floats.credit(service(TENANT_A), key(), "corr", move(PARTNER, "60", "sale-5"));
        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "40", "sale-6"));
        verify(notifier, times(2)).notifyHolder(any());
    }

    @Test
    void noNoticeWhenNoThresholdIsSet() {
        topUp(TENANT_A, PARTNER, "100");
        floats.debit(service(TENANT_A), key(), "corr", move(PARTNER, "100", "sale-1"));
        verifyNoInteractions(notifier);
    }

    @Test
    void settingTheThresholdIsAuditedWithBeforeAndAfterAndCanBeCleared() {
        topUp(TENANT_A, PARTNER, "100");
        floats.setAlertThreshold(admin(TENANT_A), "corr", new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("50"), "first"));
        PartnerFloatSummary cleared = floats.setAlertThreshold(admin(TENANT_A), "corr",
                new WalletCommands.AlertThreshold(PARTNER, null, "no longer needed"));

        assertThat(cleared.alertThreshold()).isNull();
        var events = ports.outboxEvents.stream()
                .filter(e -> PartnerFloatConstants.ACTION_ALERT_THRESHOLD.equals(e.payload().get("action"))).toList();
        assertThat(events).hasSize(2);
        assertThat(events.get(1).payload().get("reason")).isEqualTo("no longer needed");
        assertThat(events.get(1).payload().get("before").toString()).contains("50");
    }

    @Test
    void theThresholdNeedsAReasonAndMayNotBeNegative() {
        assertThatThrownBy(() -> floats.setAlertThreshold(admin(TENANT_A), "corr",
                new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("50"), " ")))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> floats.setAlertThreshold(admin(TENANT_A), "corr",
                new WalletCommands.AlertThreshold(PARTNER, new BigDecimal("-1"), "bad")))
                .isInstanceOf(WalletDomainException.class);
    }

    @Test
    void theBelowAlertListHoldsOnlyActiveFloatsBelowTheirThresholdLowestFirstAndIsPaged() {
        for (String user : List.of("p-a", "p-b", "p-c")) {
            topUp(TENANT_A, user, "100");
            floats.setAlertThreshold(admin(TENANT_A), "corr", new WalletCommands.AlertThreshold(user, new BigDecimal("80"), "watch"));
        }
        floats.debit(service(TENANT_A), key(), "corr", move("p-a", "50", "s-a"));
        floats.debit(service(TENANT_A), key(), "corr", move("p-b", "70", "s-b"));
        setStatus(TENANT_A, "p-b", AccountStatus.FROZEN);
        topUp(TENANT_A, "p-d", "5");

        PageResult<PartnerFloatSummary> page = floats.belowAlert(TENANT_A, new WalletQueryService.Paging(0, 10));
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.content()).extracting(PartnerFloatSummary::userId).containsExactly("p-a");
        assertThat(page.content().get(0).belowAlert()).isTrue();

        floats.debit(service(TENANT_A), key(), "corr", move("p-c", "90", "s-c"));
        PageResult<PartnerFloatSummary> paged = floats.belowAlert(TENANT_A, new WalletQueryService.Paging(0, 1));
        assertThat(paged.totalElements()).isEqualTo(2);
        assertThat(paged.content()).extracting(PartnerFloatSummary::userId).containsExactly("p-c");
    }

    // ------------------------------------------------------------------ top-up and statement mapping

    @Test
    void internalTopUpBuildsTheFloatFromTheIssuanceAccountAndIsIdempotent() {
        JournalView first = floats.topUp(service(TENANT_A), "top-key", "corr", move(PARTNER, "250", "pay-1"));
        JournalView again = floats.topUp(service(TENANT_A), "top-key", "corr", move(PARTNER, "250", "pay-1"));
        assertThat(first.journalType()).isEqualTo(JournalType.AGENT_FLOAT_TOPUP.name());
        assertThat(again.replayed()).isTrue();
        assertThat(floatOf(TENANT_A, PARTNER).balance()).isEqualTo(Money.of("250"));
        verify(policy, times(1)).requireIssuer(APP);
        assertLedgerBalances();
    }

    @Test
    void partnerFloatJournalTypesHaveTheirOwnStatementCategories() {
        assertThat(StatementCategory.of(JournalType.PARTNER_FLOAT_DEBIT)).isEqualTo(StatementCategory.PARTNER_FLOAT_DEBIT);
        assertThat(StatementCategory.of(JournalType.PARTNER_FLOAT_CREDIT)).isEqualTo(StatementCategory.PARTNER_FLOAT_CREDIT);
        assertThat(StatementCategory.of(JournalType.PARTNER_FLOAT_SETTLEMENT)).isEqualTo(StatementCategory.PARTNER_FLOAT_SETTLEMENT);
        assertThat(JournalType.PARTNER_FLOAT_DEBIT.blockedWhenFrozen()).isTrue();
        assertThat(JournalType.PARTNER_FLOAT_CREDIT.blockedWhenFrozen()).isTrue();
    }
}
