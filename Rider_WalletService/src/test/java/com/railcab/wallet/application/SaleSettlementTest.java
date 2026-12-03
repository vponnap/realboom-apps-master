package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.JournalStatus;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.SettlementStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Sale settlement (docs/FRANCHISE_PLAN.md steps 7 and 8): v2 party types reach agent and franchise earnings, a gateway or cash sale
 * parks its earnings in pending accounts until it is settled (once) or cancelled, wallet and offline sales settle at once.
 */
class SaleSettlementTest {

    private static final String TENANT = "t1";
    private static final String APP = "BESTRIDE";
    private static final CallerIdentity FRANCHISE_SERVICE = new CallerIdentity("SERVICE:franchise", "SERVICE", List.of("SERVICE"), null,
            TENANT, true);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final IdempotencyService idempotency = new IdempotencyService();
    private PostingService posting;
    private SaleUseCase sales;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, idempotency, clock, mock(PlatformTransactionManager.class));
        sales = new SaleUseCase(posting, mock(AppPolicy.class), idempotency);
    }

    private String key() {
        clock.advance(Duration.ofSeconds(1));
        return "k-" + (++keys);
    }

    private static WalletCommands.SaleShare v2(WalletCommands.SharePartyType type, String id, String amount) {
        return new WalletCommands.SaleShare(null, type, id, new BigDecimal(amount));
    }

    private static WalletCommands.SaleShare v1(WalletCommands.SaleParty party, String userId, String amount) {
        return new WalletCommands.SaleShare(party, userId, new BigDecimal(amount));
    }

    private JournalView sale(String eventId, WalletCommands.SaleSource source, String payer, List<WalletCommands.SaleShare> shares) {
        BigDecimal gross = shares.stream().map(WalletCommands.SaleShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return sales.sale(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.Sale(APP, "RIDE_COMPLETED", eventId, gross, source, payer,
                shares, "RIDE_COMPLETED"));
    }

    /** A gateway ride of 200: platform 40, tax 20, franchise 60, agent 30, referrer 10, driver 40. */
    private JournalView gatewaySale(String eventId) {
        return sale(eventId, WalletCommands.SaleSource.GATEWAY, null, List.of(
                v2(WalletCommands.SharePartyType.PLATFORM, null, "40.00"), v2(WalletCommands.SharePartyType.TAX, null, "20.00"),
                v2(WalletCommands.SharePartyType.FRANCHISE, "fr-1", "60.00"), v2(WalletCommands.SharePartyType.AGENT, "agent-1", "30.00"),
                new WalletCommands.SaleShare(WalletCommands.SaleParty.REFERRER, WalletCommands.SharePartyType.USER, "ref-1",
                        new BigDecimal("10.00")),
                v2(WalletCommands.SharePartyType.PROVIDER, "drv-1", "40.00")));
    }

    private Money balance(AccountType type, String owner) {
        return ports.accounts.find(AccountKey.party(TENANT, type, owner)).map(Account::balance).orElse(Money.ZERO);
    }

    private Money system(AccountType type) {
        return ports.accounts.find(AccountKey.system(TENANT, type, APP)).map(Account::balance).orElse(Money.ZERO);
    }

    private SettlementStatus status(JournalView journal) {
        return ports.journals.settlementStatus(UUID.fromString(journal.journalId())).orElse(null);
    }

    @Test
    void aGatewaySaleParksEveryEarningsShareUntilItSettles() {
        JournalView sale = gatewaySale("ride-1");

        assertThat(status(sale)).isEqualTo(SettlementStatus.PENDING);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS_PENDING, "fr-1")).isEqualTo(Money.of("60"));
        assertThat(balance(AccountType.AGENT_EARNINGS_PENDING, "agent-1")).isEqualTo(Money.of("30"));
        assertThat(balance(AccountType.CUSTOMER_WALLET_PENDING, "ref-1")).isEqualTo(Money.of("10"));
        assertThat(balance(AccountType.DRIVER_EARNINGS_PENDING, "drv-1")).isEqualTo(Money.of("40"));
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-1")).as("nothing payable yet").isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.CUSTOMER_WALLET, "ref-1")).isEqualTo(Money.ZERO);
        assertThat(system(AccountType.SYS_APP_REVENUE)).as("the platform's own share is not held back").isEqualTo(Money.of("40"));
        assertThat(ports.lots.lotsBySourceJournal(UUID.fromString(sale.journalId()))).as("no spendable credits yet").isEmpty();
    }

    @Test
    void settlingMovesTheParkedSharesOnceToThePayableAccounts() {
        JournalView sale = gatewaySale("ride-2");

        JournalView settlement = sales.settle(FRANCHISE_SERVICE, key(), "corr", "ride-2");

        assertThat(settlement.journalType()).isEqualTo(JournalType.SALE_SETTLEMENT.name());
        assertThat(status(sale)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-1")).isEqualTo(Money.of("60"));
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-1")).isEqualTo(Money.of("30"));
        assertThat(balance(AccountType.CUSTOMER_WALLET, "ref-1")).isEqualTo(Money.of("10"));
        assertThat(balance(AccountType.DRIVER_EARNINGS, "drv-1")).isEqualTo(Money.of("40"));
        assertThat(balance(AccountType.FRANCHISE_EARNINGS_PENDING, "fr-1")).isEqualTo(Money.ZERO);
        Account franchise = ports.accounts.find(AccountKey.party(TENANT, AccountType.FRANCHISE_EARNINGS, "fr-1")).orElseThrow();
        assertThat(franchise.ownerType()).as("owned by the franchise, created on first posting").isEqualTo(OwnerType.FRANCHISE);
        List<CreditLot> lots = ports.lots.lotsBySourceJournal(UUID.fromString(settlement.journalId()));
        assertThat(lots).as("the referrer's share is spendable now").hasSize(1);
        assertThat(lots.get(0).remainingAmount()).isEqualTo(Money.of("10"));

        JournalView again = sales.settle(FRANCHISE_SERVICE, key(), "corr", "ride-2");
        assertThat(again.replayed()).isTrue();
        assertThat(again.journalId()).isEqualTo(settlement.journalId());
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-1")).as("settled once").isEqualTo(Money.of("60"));
    }

    @Test
    void settlingRecoversTheProvidersDuesFirst() {
        sale("cash-ride", WalletCommands.SaleSource.CASH, null, List.of(v2(WalletCommands.SharePartyType.PLATFORM, null, "30.00"),
                v2(WalletCommands.SharePartyType.PROVIDER, "drv-2", "70.00")));
        assertThat(balance(AccountType.DRIVER_DUES, "drv-2")).isEqualTo(Money.of("30"));
        gatewaySaleFor("drv-2", "ride-3");

        sales.settle(FRANCHISE_SERVICE, key(), "corr", "ride-3");

        assertThat(balance(AccountType.DRIVER_DUES, "drv-2")).isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.DRIVER_EARNINGS, "drv-2")).isEqualTo(Money.of("20"));
    }

    private void gatewaySaleFor(String driver, String eventId) {
        sale(eventId, WalletCommands.SaleSource.GATEWAY, null, List.of(v2(WalletCommands.SharePartyType.PLATFORM, null, "50.00"),
                v2(WalletCommands.SharePartyType.PROVIDER, driver, "50.00")));
    }

    @Test
    void aCashSaleParksTheOthersSharesAndCollectsFromTheProviderAtOnce() {
        JournalView sale = sale("cash-1", WalletCommands.SaleSource.CASH, null, List.of(
                v2(WalletCommands.SharePartyType.PLATFORM, null, "10.00"), v2(WalletCommands.SharePartyType.AGENT, "agent-2", "5.00"),
                v2(WalletCommands.SharePartyType.PROVIDER, "drv-3", "85.00")));

        assertThat(status(sale)).isEqualTo(SettlementStatus.PENDING);
        assertThat(balance(AccountType.DRIVER_DUES, "drv-3")).as("owed at once: the provider holds the cash").isEqualTo(Money.of("15"));
        assertThat(balance(AccountType.AGENT_EARNINGS_PENDING, "agent-2")).isEqualTo(Money.of("5"));
        assertThat(balance(AccountType.DRIVER_EARNINGS_PENDING, "drv-3")).as("the provider kept their share").isEqualTo(Money.ZERO);
    }

    @Test
    void walletAndOfflineSalesSettleAtOnce() {
        posting.grant(CommandContext.system(TENANT, "grant-1", "h", null), "rider-1", APP, Money.of("100"), "seed");
        JournalView wallet = sale("w-1", WalletCommands.SaleSource.WALLET, "rider-1", List.of(
                v2(WalletCommands.SharePartyType.PLATFORM, null, "20.00"), v2(WalletCommands.SharePartyType.FRANCHISE, "fr-2", "30.00")));
        JournalView offline = sale("o-1", WalletCommands.SaleSource.OFFLINE, "ops-1", List.of(
                v2(WalletCommands.SharePartyType.AGENT, "agent-3", "25.00")));

        assertThat(status(wallet)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(status(offline)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-2")).isEqualTo(Money.of("30"));
        assertThat(balance(AccountType.AGENT_EARNINGS, "agent-3")).isEqualTo(Money.of("25"));
        JournalView settle = sales.settle(FRANCHISE_SERVICE, key(), "corr", "w-1");
        assertThat(settle.replayed()).as("nothing to settle: the sale answers").isTrue();
        assertThat(settle.journalId()).isEqualTo(wallet.journalId());
    }

    @Test
    void aSaleWithNothingToParkIsSettledAtOnce() {
        JournalView sale = sale("sys-only", WalletCommands.SaleSource.GATEWAY, null, List.of(
                v2(WalletCommands.SharePartyType.PLATFORM, null, "60.00"), v1(WalletCommands.SaleParty.AGENT, null, "40.00")));

        assertThat(status(sale)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(system(AccountType.SYS_UNASSIGNED_SHARES)).isEqualTo(Money.of("40"));
    }

    @Test
    void withNoPendingSourcesAGatewaySaleSettlesAtOnce() {
        SaleUseCase immediate = new SaleUseCase(posting, mock(AppPolicy.class), idempotency,
                new SettlementSettings(Set.of(), Duration.ofDays(1)));
        JournalView sale = immediate.sale(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.Sale(APP, "RIDE_COMPLETED", "now-1",
                new BigDecimal("10.00"), WalletCommands.SaleSource.GATEWAY, null,
                List.of(v2(WalletCommands.SharePartyType.FRANCHISE, "fr-3", "10.00"))));

        assertThat(status(sale)).isEqualTo(SettlementStatus.SETTLED);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-3")).isEqualTo(Money.of("10"));
    }

    @Test
    void cancellingAPendingSaleReversesItWhole() {
        JournalView sale = gatewaySale("ride-4");

        JournalView reversal = sales.cancel(FRANCHISE_SERVICE, key(), "corr", "ride-4", "payment failed");

        assertThat(reversal.journalType()).isEqualTo(JournalType.REVERSAL.name());
        assertThat(status(sale)).isEqualTo(SettlementStatus.CANCELLED);
        assertThat(ports.journals.findById(UUID.fromString(sale.journalId())).orElseThrow().status()).isEqualTo(JournalStatus.REVERSED);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS_PENDING, "fr-1")).isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.DRIVER_EARNINGS_PENDING, "drv-1")).isEqualTo(Money.ZERO);
        assertThat(system(AccountType.SYS_APP_REVENUE)).isEqualTo(Money.ZERO);
        assertThat(system(AccountType.SYS_GATEWAY_CLEARING)).isEqualTo(Money.ZERO);

        JournalView again = sales.cancel(FRANCHISE_SERVICE, key(), "corr", "ride-4", "payment failed");
        assertThat(again.replayed()).isTrue();
        assertThat(again.journalId()).isEqualTo(reversal.journalId());
        assertRefused(() -> sales.settle(FRANCHISE_SERVICE, key(), "corr", "ride-4"), WalletErrorCode.SALE_NOT_PENDING);
    }

    @Test
    void aSettledSaleCanNotBeCancelledNorReversedWholeButCanBeRefunded() {
        JournalView sale = gatewaySale("ride-5");
        assertRefused(() -> sales.saleRefund(FRANCHISE_SERVICE, key(), "corr", refund("ride-5", "r-0")), WalletErrorCode.VALIDATION_ERROR);
        JournalView settlement = sales.settle(FRANCHISE_SERVICE, key(), "corr", "ride-5");

        assertRefused(() -> sales.cancel(FRANCHISE_SERVICE, key(), "corr", "ride-5", "late"), WalletErrorCode.SALE_NOT_PENDING);
        assertRefused(() -> posting.reverse(CommandContext.system(TENANT, "rev-1", "h", null), UUID.fromString(sale.journalId()), "x"),
                WalletErrorCode.VALIDATION_ERROR);

        JournalView refunded = sales.saleRefund(FRANCHISE_SERVICE, key(), "corr", refund("ride-5", "r-1"));
        assertThat(refunded.journalType()).isEqualTo(JournalType.SALE_REFUND.name());
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-1")).isEqualTo(Money.of("54"));
        assertThat(balance(AccountType.CUSTOMER_WALLET, "ref-1")).isEqualTo(Money.of("9"));
        assertThat(ports.lots.lotsBySourceJournal(UUID.fromString(settlement.journalId())).get(0).remainingAmount())
                .as("the settled share's lot is reduced").isEqualTo(Money.of("9"));
    }

    /** A tenth of ride-5: platform 4, franchise 6, referrer 1. */
    private static WalletCommands.SaleRefund refund(String eventId, String refundId) {
        return new WalletCommands.SaleRefund(APP, eventId, refundId, new BigDecimal("11.00"), List.of(
                v2(WalletCommands.SharePartyType.PLATFORM, null, "4.00"), v2(WalletCommands.SharePartyType.FRANCHISE, "fr-1", "6.00"),
                new WalletCommands.SaleShare(WalletCommands.SaleParty.REFERRER, WalletCommands.SharePartyType.USER, "ref-1",
                        new BigDecimal("1.00"))));
    }

    @Test
    void anAdministratorsReversalOfAPendingSaleCancelsIt() {
        JournalView sale = gatewaySale("ride-6");

        posting.reverse(CommandContext.system(TENANT, "rev-6", "h", null), UUID.fromString(sale.journalId()), "mistake");

        assertThat(status(sale)).isEqualTo(SettlementStatus.CANCELLED);
        assertThat(balance(AccountType.AGENT_EARNINGS_PENDING, "agent-1")).isEqualTo(Money.ZERO);
    }

    @Test
    void anotherOrganizationCanNotSettleOrCancelTheSale() {
        gatewaySale("ride-7");
        CallerIdentity other = new CallerIdentity("SERVICE:franchise", "SERVICE", List.of("SERVICE"), null, "t2", true);

        assertRefused(() -> sales.settle(other, key(), "corr", "ride-7"), WalletErrorCode.NOT_FOUND);
        assertRefused(() -> sales.cancel(other, key(), "corr", "ride-7", "x"), WalletErrorCode.NOT_FOUND);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS_PENDING, "fr-1")).isEqualTo(Money.of("60"));
    }

    @Test
    void settleAndCancelNeedAKeyAnEventAndAReason() {
        assertRefused(() -> sales.settle(FRANCHISE_SERVICE, null, "corr", "x"), WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        assertRefused(() -> sales.settle(FRANCHISE_SERVICE, key(), "corr", " "), WalletErrorCode.VALIDATION_ERROR);
        assertRefused(() -> sales.cancel(FRANCHISE_SERVICE, key(), "corr", "x", null), WalletErrorCode.VALIDATION_ERROR);
        assertRefused(() -> sales.settle(FRANCHISE_SERVICE, key(), "corr", "never-booked"), WalletErrorCode.NOT_FOUND);
    }

    @Test
    void settlementSettingsNeverHoldBackWalletOrOfflineMoney() {
        SettlementSettings settings = new SettlementSettings(EnumSet.allOf(WalletCommands.SaleSource.class), Duration.ZERO);

        assertThat(settings.pending(WalletCommands.SaleSource.WALLET)).isFalse();
        assertThat(settings.pending(WalletCommands.SaleSource.OFFLINE)).isFalse();
        assertThat(settings.pending(WalletCommands.SaleSource.GATEWAY)).isTrue();
        assertThat(settings.staleAfter()).as("a zero window falls back to the default").isEqualTo(SettlementSettings.DEFAULT_STALE_AFTER);
        assertThat(SettlementSettings.defaults().pendingSources())
                .containsExactlyInAnyOrder(WalletCommands.SaleSource.GATEWAY, WalletCommands.SaleSource.CASH);
    }

    @Test
    void pendingTwinsMapToTheirPayableAccounts() {
        assertThat(AccountType.FRANCHISE_EARNINGS.pendingTwin()).isEqualTo(AccountType.FRANCHISE_EARNINGS_PENDING);
        assertThat(AccountType.AGENT_EARNINGS_PENDING.settlesTo()).isEqualTo(AccountType.AGENT_EARNINGS);
        assertThat(AccountType.CUSTOMER_WALLET_PENDING.pending()).isTrue();
        assertThat(AccountType.SYS_SALES.pending()).isFalse();
        assertThat(AccountType.SYS_SALES.pendingTwin()).isNull();
        assertThat(AccountType.FRANCHISE_EARNINGS.ownerType()).isEqualTo(OwnerType.FRANCHISE);
    }

    private static void assertRefused(Runnable call, WalletErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(WalletDomainException.class)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(code);
    }
}
