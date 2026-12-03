package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.AppSummaryRow;
import com.railcab.wallet.application.view.Overview;
import com.railcab.wallet.application.view.OverviewAppRow;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.WalletApp;
import com.railcab.wallet.domain.port.WalletAppRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** System figures are derived from system-account entries by direction, account type and journal type. */
class ReportQueryServiceTest {

    private static final String TENANT = "org-a";
    private final WalletReadPort read = mock(WalletReadPort.class);
    private final WalletAppRepository apps = mock(WalletAppRepository.class);
    private ReportQueryService service;

    @BeforeEach
    void setUp() {
        WalletSettings s = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"), Duration.ofHours(1),
                Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        service = new ReportQueryService(read, apps, s);
        when(apps.findAll()).thenReturn(List.of(new WalletApp("QUIET", "Quiet", true, true, true, 0)));
    }

    private static WalletReadPort.SystemTotal total(String app, AccountType type, JournalType journal,
                                                    Direction direction, String amount) {
        return new WalletReadPort.SystemTotal(app, type, journal, direction, new BigDecimal(amount));
    }

    @Test
    void appSummaryAppliesTheSignRulesOfEachSystemAccount() {
        when(read.systemTotals(TENANT, null, null)).thenReturn(List.of(
                total("A", AccountType.SYS_ISSUANCE, JournalType.AGENT_LOAD, Direction.DEBIT, "100"),
                total("A", AccountType.SYS_ISSUANCE, JournalType.REVERSAL, Direction.CREDIT, "10"),
                total("A", AccountType.SYS_PURCHASE_CLEARING, JournalType.PURCHASE, Direction.DEBIT, "50"),
                total("A", AccountType.SYS_PURCHASE_CLEARING, JournalType.REFUND, Direction.CREDIT, "5"),
                total("A", AccountType.SYS_COMMISSION_EXPENSE, JournalType.AGENT_COMMISSION, Direction.DEBIT, "7"),
                total("A", AccountType.SYS_COMMISSION_EXPENSE, JournalType.REVERSAL, Direction.CREDIT, "2"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.CONSUME, Direction.CREDIT, "40"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.HOLD_CAPTURE, Direction.CREDIT, "20"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.REFUND, Direction.DEBIT, "6"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.REVERSAL, Direction.DEBIT, "4"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.ADJUSTMENT, Direction.CREDIT, "999"),
                total("A", AccountType.SYS_APP_REVENUE, JournalType.CONSUME, Direction.DEBIT, "999"),
                total("A", AccountType.SYS_EXPIRED, JournalType.ADJUSTMENT, Direction.CREDIT, "3"),
                total("A", AccountType.SYS_EXPIRED, JournalType.ADJUSTMENT, Direction.DEBIT, "1"),
                total("A", AccountType.CUSTOMER_WALLET, JournalType.CONSUME, Direction.CREDIT, "888"),
                total("A", AccountType.SYS_ADJUSTMENT, JournalType.ADJUSTMENT, Direction.DEBIT, "777"),
                total(null, AccountType.SYS_ISSUANCE, JournalType.AGENT_LOAD, Direction.DEBIT, "666"),
                total("B", AccountType.SYS_ISSUANCE, JournalType.AGENT_LOAD, Direction.DEBIT, "1")));

        List<AppSummaryRow> rows = service.appSummary(TENANT, null, null);

        assertThat(rows).extracting(AppSummaryRow::appCode).containsExactly("A", "B", "QUIET");
        AppSummaryRow a = rows.get(0);
        assertThat(a.issued().value()).isEqualByComparingTo("90.00");
        assertThat(a.purchased().value()).isEqualByComparingTo("45.00");
        assertThat(a.commission().value()).isEqualByComparingTo("5.00");
        assertThat(a.consumed().value()).isEqualByComparingTo("56.00");
        assertThat(a.refunded().value()).isEqualByComparingTo("6.00");
        assertThat(rows.get(2).issued().value()).isEqualByComparingTo("0.00");
    }

    @Test
    void overviewAddsUpTheLiabilityAndIncludesExpiredAndTheLastCheck() {
        when(read.partyTotals(TENANT)).thenReturn(new WalletReadPort.PartyTotals(Money.of("10"), Money.of("2"),
                Money.of("30"), Money.of("4"), 5, 3));
        when(read.systemTotals(TENANT, null, null)).thenReturn(List.of(
                total("A", AccountType.SYS_EXPIRED, JournalType.ADJUSTMENT, Direction.CREDIT, "8")));
        ReconciliationRunView last = mock(ReconciliationRunView.class);
        when(read.lastReconciliation()).thenReturn(Optional.of(last));

        Overview o = service.overview(TENANT);

        assertThat(o.totalLiability().value()).isEqualByComparingTo("46.00");
        assertThat(o.customerCount()).isEqualTo(5);
        assertThat(o.agentCount()).isEqualTo(3);
        assertThat(o.lastReconciliation()).isNull();
        org.mockito.Mockito.verify(read, org.mockito.Mockito.never()).lastReconciliation();
        assertThat(o.perApp()).extracting(OverviewAppRow::appCode).containsExactly("A", "QUIET");
        assertThat(o.perApp().get(0).expired().value()).isEqualByComparingTo("8.00");

        when(read.lastReconciliation()).thenReturn(Optional.empty());
        assertThat(service.overview(TENANT).lastReconciliation()).isNull();
    }

    @Test
    void defaultOrganizationCanReadTheGlobalReconciliationSummary() {
        when(read.partyTotals("default")).thenReturn(new WalletReadPort.PartyTotals(Money.ZERO, Money.ZERO,
                Money.ZERO, Money.ZERO, 0, 0));
        when(read.systemTotals("default", null, null)).thenReturn(List.of());
        ReconciliationRunView last = mock(ReconciliationRunView.class);
        when(read.lastReconciliation()).thenReturn(Optional.of(last));

        assertThat(service.overview("default").lastReconciliation()).isSameAs(last);
    }

    @Test
    void driversEarningsAreOwedSoTheyCountInTheLiabilityAndTheirDuesAreShownApart() {
        when(read.partyTotals(TENANT)).thenReturn(new WalletReadPort.PartyTotals(Money.of("10"), Money.of("2"),
                Money.of("30"), Money.of("4"), 5, 3, Money.of("173.50"), Money.of("15.00")));
        when(read.systemTotals(TENANT, null, null)).thenReturn(List.of());
        when(read.lastReconciliation()).thenReturn(Optional.empty());

        Overview o = service.overview(TENANT);

        assertThat(o.totalLiability().value()).isEqualByComparingTo("219.50");
        assertThat(o.driverEarningsOwed().value()).isEqualByComparingTo("173.50");
        assertThat(o.driverDuesOwed().value()).isEqualByComparingTo("15.00");
    }

    @Test
    void settlementIsDelegatedWithTheCallersOrganization() {
        when(read.settlement(TENANT, null, null)).thenReturn(List.of());
        assertThat(service.settlement(TENANT, null, null)).isEmpty();
        verify(read).settlement(TENANT, null, null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void reconciliationRunsAreReadableOnlyByThePlatformOrganization() {
        PageResult<ReconciliationRunView> page = mock(PageResult.class);
        when(read.reconciliationRuns(0, 20)).thenReturn(page);
        assertThat(service.reconciliationRuns("default", WalletQueryService.Paging.of(0, 20))).isSameAs(page);
        assertThatThrownBy(() -> service.reconciliationRuns(TENANT, WalletQueryService.Paging.of(0, 20)))
                .isInstanceOf(WalletDomainException.class);
    }
}
