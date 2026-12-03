package com.railcab.wallet.application.statement;

import com.railcab.wallet.common.money.LedgerCurrency;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.AdminAuditRecorder;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.PersonNameService;
import com.railcab.wallet.application.port.StatementReadPort;
import com.railcab.wallet.config.StatementProperties;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.port.AccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The arithmetic, ownership rules, caps and reconciliation of a statement, with the read model faked. */
class StatementServiceTest {

    private static final String TENANT = "org-a";
    private static final UUID ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private final StatementReadPort read = mock(StatementReadPort.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final PersonNameService names = mock(PersonNameService.class);
    private final AdminAuditRecorder audit = mock(AdminAuditRecorder.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-04T08:00:00Z"));
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private StatementService service;
    private Account wallet;

    /** The ledger currency setting (railcab.wallet.currency), not a literal: AED here; the previous value is given back. */
    private String ledgerCurrencyBefore;

    @BeforeEach
    void pinLedgerCurrency() {
        ledgerCurrencyBefore = LedgerCurrency.code();
        LedgerCurrency.configure("AED");
    }

    @AfterEach
    void restoreLedgerCurrency() {
        LedgerCurrency.configure(ledgerCurrencyBefore);
    }

    @BeforeEach
    void setUp() {
        service = new StatementService(read, accounts, names, audit, new StatementProperties(null, 100, 3, "Test Org"),
                clock, mock(PlatformTransactionManager.class));
        wallet = account(TENANT, "u-1", "250.00");
        when(accounts.find(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, "u-1"))).thenReturn(Optional.of(wallet));
        when(accounts.findById(ACCOUNT_ID)).thenReturn(Optional.of(wallet));
        Logger logger = (Logger) LoggerFactory.getLogger(StatementService.class);
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger(StatementService.class)).detachAppender(logs);
    }

    private static Account account(String tenant, String owner, String balance) {
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        return new Account(ACCOUNT_ID, "CW-1", OwnerType.CUSTOMER, owner, AccountType.CUSTOMER_WALLET, null, tenant,
                Direction.CREDIT, Money.of(balance), Money.ZERO, AccountStatus.ACTIVE, 0, t, t);
    }

    private StatementService.Locator mine() {
        return StatementService.Locator.owned(TENANT, "u-1", AccountType.CUSTOMER_WALLET);
    }

    private static StatementReadPort.Flow flow(String type, Direction d, String amount, long count) {
        return new StatementReadPort.Flow(type, d, new BigDecimal(amount), count);
    }

    @Test
    void aMonthRollsFromTheOpeningBalanceThroughCreditsAndDebitsToTheRecordedClosingBalance() {
        Instant to = Instant.parse("2026-10-31T18:30:00Z");
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("100.00"));
        when(read.flows(eq(ACCOUNT_ID), eq(null), any(), any())).thenReturn(List.of(
                flow("ADMIN_GRANT", Direction.CREDIT, "300.00", 2), flow("CONSUME", Direction.DEBIT, "150.00", 3)));
        when(read.recordedBalanceBefore(ACCOUNT_ID, to)).thenReturn(Optional.of(new BigDecimal("250.00")));

        StatementView view = service.statement(mine(), "2026-10", null, null, null, "corr-1");

        assertThat(view.openingBalance().value()).isEqualByComparingTo("100.00");
        assertThat(view.closingBalance().value()).isEqualByComparingTo("250.00");
        assertThat(view.totals()).isEqualTo(new StatementView.Totals(LedgerCurrency.amount(new BigDecimal("300.00")), LedgerCurrency.amount(new BigDecimal("150.00")), 5));
        assertThat(view.reconciled()).isTrue();
        assertThat(view.categories()).extracting(StatementView.CategoryRow::category).containsExactly("ADMIN_GRANT", "SPEND");
        assertThat(view.period().from()).isEqualTo("2026-09-30T18:30:00Z");
        assertThat(view.period().to()).isEqualTo("2026-10-31T18:30:00Z");
        assertThat(view.period().timezone()).isEqualTo("Asia/Kolkata");
        assertThat(view.account().currency()).isEqualTo("AED");
        assertThat(view.openingBalance().code()).isEqualTo("AED");
        assertThat(logs.list).noneMatch(e -> e.getLevel() == Level.ERROR);
    }

    @Test
    void aMonthWithOnlyDebitsHasAnEmptyCreditSideAndStillReconciles() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("80.00"));
        when(read.flows(eq(ACCOUNT_ID), eq(null), any(), any())).thenReturn(List.of(flow("CONSUME", Direction.DEBIT, "30.00", 1)));
        when(read.recordedBalanceBefore(eq(ACCOUNT_ID), any())).thenReturn(Optional.of(new BigDecimal("50.00")));

        StatementView view = service.statement(mine(), "2026-10", null, null, null, "c");

        assertThat(view.totals().credits().value()).isEqualByComparingTo("0.00");
        assertThat(view.totals().debits().value()).isEqualByComparingTo("30.00");
        assertThat(view.reconciled()).isTrue();
    }

    @Test
    void aMonthWithoutActivityShowsTheOpeningAsTheClosingAndFetchesNoLines() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("42.00"));
        when(read.flows(eq(ACCOUNT_ID), eq(null), any(), any())).thenReturn(List.of());
        when(read.recordedBalanceBefore(eq(ACCOUNT_ID), any())).thenReturn(Optional.of(new BigDecimal("42.00")));

        StatementView view = service.statement(mine(), "2026-09", null, null, null, "c");

        assertThat(view.lines()).isEmpty();
        assertThat(view.totalLines()).isZero();
        assertThat(view.totalPages()).isZero();
        assertThat(view.openingBalance()).isEqualTo(view.closingBalance());
        assertThat(view.closingBalance().value()).isEqualByComparingTo("42.00");
        assertThat(view.reconciled()).isTrue();
        verify(read, never()).lines(any(), any(), any(), any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void theCurrentMonthClosesOnTheAccountsCachedBalanceTakenInTheSameSnapshot() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("100.00"));
        when(read.flows(eq(ACCOUNT_ID), eq(null), any(), any())).thenReturn(List.of(flow("ADMIN_GRANT", Direction.CREDIT, "150.00", 1)));

        StatementView view = service.statement(mine(), null, null, null, null, "c");

        assertThat(view.period().month()).isEqualTo("2026-11");
        assertThat(view.closingBalance().value()).isEqualByComparingTo("250.00");
        assertThat(view.reconciled()).isTrue();
        verify(read, never()).recordedBalanceBefore(any(), any());
    }

    @Test
    void whenTheRecordedBalanceDisagreesTheStatementIsStillReturnedFlaggedAndLoggedAtErrorWithTheCorrelationId() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("100.00"));
        when(read.flows(eq(ACCOUNT_ID), eq(null), any(), any())).thenReturn(List.of(flow("ADMIN_GRANT", Direction.CREDIT, "10.00", 1)));
        when(read.recordedBalanceBefore(eq(ACCOUNT_ID), any())).thenReturn(Optional.of(new BigDecimal("999.00")));

        StatementView view = service.statement(mine(), "2026-10", null, null, null, "corr-77");

        assertThat(view.reconciled()).isFalse();
        assertThat(view.closingBalance().value()).isEqualByComparingTo("999.00");
        assertThat(logs.list).filteredOn(e -> e.getLevel() == Level.ERROR).singleElement().satisfies(e -> {
            assertThat(e.getFormattedMessage()).contains("wallet.statement.unreconciled", "corr-77", ACCOUNT_ID.toString(),
                    "2026-10", "999.00");
        });
    }

    @Test
    void anAppFilterReconcilesAgainstWhatThatAppsEntriesAddUpToBecauseTheBalanceIsPooled() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq("MATRIMONY"), eq(Instant.parse("2026-09-30T18:30:00Z"))))
                .thenReturn(new BigDecimal("10.00"));
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq("MATRIMONY"), eq(Instant.parse("2026-10-31T18:30:00Z"))))
                .thenReturn(new BigDecimal("25.00"));
        when(read.flows(eq(ACCOUNT_ID), eq("MATRIMONY"), any(), any())).thenReturn(List.of(flow("ADMIN_GRANT", Direction.CREDIT, "15.00", 1)));

        StatementView view = service.statement(mine(), "2026-10", " MATRIMONY ", null, null, "c");

        assertThat(view.account().appCode()).isEqualTo("MATRIMONY");
        assertThat(view.reconciled()).isTrue();
        verify(read, never()).recordedBalanceBefore(any(), any());
    }

    @Test
    void pagingUsesTheCappedSizeAndTheTotalsStayThoseOfTheWholeMonth() {
        when(read.netBefore(any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(read.flows(any(), any(), any(), any())).thenReturn(List.of(flow("CONSUME", Direction.DEBIT, "500.00", 250)));
        when(read.recordedBalanceBefore(any(), any())).thenReturn(Optional.of(new BigDecimal("-500.00")));

        StatementView view = service.statement(mine(), "2026-10", null, 2, 100000, "c");

        ArgumentCaptor<Integer> offset = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<Integer> limit = ArgumentCaptor.forClass(Integer.class);
        verify(read).lines(any(), any(), any(), any(), any(), any(), offset.capture(), limit.capture());
        assertThat(limit.getValue()).isEqualTo(100);
        assertThat(offset.getValue()).isEqualTo(200);
        assertThat(view.size()).isEqualTo(100);
        assertThat(view.page()).isEqualTo(2);
        assertThat(view.totalLines()).isEqualTo(250);
        assertThat(view.totalPages()).isEqualTo(3);
        assertThat(view.totals().count()).isEqualTo(250);
    }

    @Test
    void aBlankOrMissingSizeUsesTheDefaultPage() {
        when(read.netBefore(any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(read.flows(any(), any(), any(), any())).thenReturn(List.of(flow("CONSUME", Direction.DEBIT, "1.00", 1)));
        when(read.recordedBalanceBefore(any(), any())).thenReturn(Optional.of(new BigDecimal("-1.00")));

        assertThat(service.statement(mine(), "2026-10", null, -4, 0, "c").size()).isEqualTo(50);
    }

    @Test
    void aPersonWithoutAnAccountGetsAnEmptyReconciledStatementNotAnError() {
        StatementService.Locator none = StatementService.Locator.owned(TENANT, "nobody", AccountType.CUSTOMER_WALLET);
        when(accounts.find(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, "nobody"))).thenReturn(Optional.empty());

        StatementView view = service.statement(none, "2026-10", null, null, null, "c");

        assertThat(view.account().accountId()).isNull();
        assertThat(view.openingBalance().value()).isEqualByComparingTo("0.00");
        assertThat(view.closingBalance().value()).isEqualByComparingTo("0.00");
        assertThat(view.reconciled()).isTrue();
        assertThat(view.lines()).isEmpty();
        assertThat(service.months(none).months()).isEmpty();
        assertThat(service.summary(none, 2026, null, "c").months()).hasSize(12);
    }

    @Test
    void anAdminCannotReadAnAccountOfAnotherOrganizationOrOneThatDoesNotExist() {
        assertThatThrownBy(() -> service.statement(StatementService.Locator.byId("org-b", ACCOUNT_ID), "2026-10", null, null,
                null, "c")).isInstanceOfSatisfying(WalletDomainException.class,
                e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        UUID missing = UUID.randomUUID();
        when(accounts.findById(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.months(StatementService.Locator.byId(TENANT, missing)))
                .isInstanceOf(WalletDomainException.class);
    }

    @Test
    void theAccountSelectorMapsToTheFourPersonalAccountsAndRejectsAnythingElse() {
        assertThat(StatementService.accountType(null)).isEqualTo(AccountType.CUSTOMER_WALLET);
        assertThat(StatementService.accountType(" held ")).isEqualTo(AccountType.CUSTOMER_HELD);
        assertThat(StatementService.accountType("float")).isEqualTo(AccountType.AGENT_FLOAT);
        assertThat(StatementService.accountType("EARNINGS")).isEqualTo(AccountType.AGENT_EARNINGS);
        assertThatThrownBy(() -> StatementService.accountType("SYS_ISSUANCE")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void aMalformedMonthOrYearIsAValidationError() {
        assertThatThrownBy(() -> service.statement(mine(), "October", null, null, null, "c"))
                .isInstanceOfSatisfying(WalletDomainException.class, e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));
        assertThatThrownBy(() -> service.statement(mine(), "1999-12", null, null, null, "c")).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> service.summary(mine(), 3000, null, "c")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void anExportOverTheLineCapIsRefusedWithStatementTooLargeAndNothingIsAudited() {
        when(read.netBefore(any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(read.flows(any(), any(), any(), any())).thenReturn(List.of(flow("CONSUME", Direction.DEBIT, "4.00", 4)));

        assertThatThrownBy(() -> service.export(caller(), mine(), "2026-10", null, "csv", "c"))
                .isInstanceOfSatisfying(WalletDomainException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(WalletErrorCode.STATEMENT_TOO_LARGE);
                    assertThat(e.getMessage()).contains("4 lines", "at most 3");
                });
        verify(audit, never()).record(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void anExportReadsEveryLineAuditsWhoExportedWhichAccountAndMonthAndAddsTheHolderName() {
        when(read.netBefore(any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(read.flows(any(), any(), any(), any())).thenReturn(List.of(flow("ADMIN_GRANT", Direction.CREDIT, "10.00", 2)));
        when(read.recordedBalanceBefore(any(), any())).thenReturn(Optional.of(new BigDecimal("10.00")));
        when(names.names(TENANT, "u-1")).thenReturn(Map.of("u-1", "Asha Rao"));

        StatementService.ExportData data = service.export(caller(), mine(), "2026-10", null, "pdf", "corr-9");

        ArgumentCaptor<Integer> limit = ArgumentCaptor.forClass(Integer.class);
        verify(read).lines(any(), any(), any(), any(), any(), any(), eq(0), limit.capture());
        assertThat(limit.getValue()).isEqualTo(2);
        assertThat(data.holderName()).isEqualTo("Asha Rao");
        assertThat(data.title()).isEqualTo("Test Org");
        assertThat(data.generatedAt()).isEqualTo(clock.instant());
        assertThat(data.statement().totalPages()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> after = ArgumentCaptor.forClass(Map.class);
        verify(audit).record(any(CallerIdentity.class), eq("STATEMENT_EXPORT"), eq("ACCOUNT"), eq(ACCOUNT_ID.toString()),
                eq(null), after.capture(), eq(null), eq("corr-9"));
        assertThat(after.getValue()).containsEntry("month", "2026-10").containsEntry("format", "pdf")
                .containsEntry("lines", 2L).containsEntry("ownerId", "u-1");
    }

    @Test
    void theYearSummaryRollsMonthToMonthAndChecksTheYearEndAgainstTheRecordedBalance() {
        when(read.netBefore(eq(ACCOUNT_ID), eq(Direction.CREDIT), eq(null), any())).thenReturn(new BigDecimal("5.00"));
        when(read.monthFlows(eq(ACCOUNT_ID), eq(null), eq("Asia/Kolkata"), any(), any())).thenReturn(List.of(
                new StatementReadPort.MonthFlow("2025-02", Direction.CREDIT, new BigDecimal("100.00"), 2),
                new StatementReadPort.MonthFlow("2025-02", Direction.DEBIT, new BigDecimal("30.00"), 1),
                new StatementReadPort.MonthFlow("2025-04", Direction.DEBIT, new BigDecimal("10.00"), 1)));
        when(read.recordedBalanceBefore(eq(ACCOUNT_ID), any())).thenReturn(Optional.of(new BigDecimal("65.00")));

        StatementView.YearSummary summary = service.summary(mine(), 2025, null, "c");

        assertThat(summary.months()).hasSize(12);
        assertThat(summary.openingBalance().value()).isEqualByComparingTo("5.00");
        StatementView.MonthRow feb = summary.months().get(1);
        assertThat(feb).isEqualTo(new StatementView.MonthRow("2025-02", LedgerCurrency.amount(new BigDecimal("5.00")),
                LedgerCurrency.amount(new BigDecimal("100.00")), LedgerCurrency.amount(new BigDecimal("30.00")),
                LedgerCurrency.amount(new BigDecimal("75.00")), 3));
        assertThat(summary.months().get(2).openingBalance().value()).isEqualByComparingTo("75.00");
        assertThat(summary.months().get(3).closingBalance().value()).isEqualByComparingTo("65.00");
        assertThat(summary.closingBalance().value()).isEqualByComparingTo("65.00");
        assertThat(summary.reconciled()).isTrue();
    }

    @Test
    void aYearThatDoesNotAddUpIsFlaggedAndLogged() {
        when(read.netBefore(any(), any(), any(), any())).thenReturn(BigDecimal.ZERO);
        when(read.monthFlows(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(read.recordedBalanceBefore(any(), any())).thenReturn(Optional.of(new BigDecimal("1.00")));

        assertThat(service.summary(mine(), 2025, null, "corr-5").reconciled()).isFalse();
        assertThat(logs.list).anyMatch(e -> e.getLevel() == Level.ERROR && e.getFormattedMessage().contains("corr-5"));
    }

    @Test
    void theMonthPickerListsMonthsNewestFirstInTheStatementZone() {
        when(read.activeMonths(ACCOUNT_ID, "Asia/Kolkata")).thenReturn(List.of(
                new StatementReadPort.MonthCount("2026-10", 4), new StatementReadPort.MonthCount("2026-08", 1)));

        StatementView.Months months = service.months(mine());

        assertThat(months.months()).extracting(StatementView.MonthActivity::month).containsExactly("2026-10", "2026-08");
        assertThat(months.timezone()).isEqualTo("Asia/Kolkata");
    }

    private static CallerIdentity caller() {
        return new CallerIdentity("u-1", "CUSTOMER", List.of("CUSTOMER"), null, TENANT, false);
    }
}
