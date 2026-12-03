package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.SettlementStatus;
import com.railcab.wallet.domain.model.StatementCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * A driver's subscription in Wallet (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D6, D7): a SALE paid from the driver's earnings
 * (source EARNINGS: earnings first, the rest to dues, never pending, never refunded here) and the platform-funded cashback
 * (PROMOTION_CREDIT: dues recovered first, then earnings; once per event).
 */
class EarningsSaleAndPromotionTest {

    private static final String TENANT = "t1";
    private static final String APP = "BESTRIDE_RIDER_APP";
    private static final String DRIVER = "drv-1";
    private static final CallerIdentity FRANCHISE_SERVICE = new CallerIdentity("SERVICE:franchise", "SERVICE", List.of("SERVICE"), null,
            TENANT, true);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final IdempotencyService idempotency = new IdempotencyService();
    private SaleUseCase sales;
    private DriverEarningsUseCase drivers;
    private int keys;

    @BeforeEach
    void setUp() {
        PostingService posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds, ports.outbox, idempotency, clock,
                mock(PlatformTransactionManager.class));
        sales = new SaleUseCase(posting, mock(AppPolicy.class), idempotency);
        drivers = new DriverEarningsUseCase(posting, ports.accounts, mock(AppPolicy.class), idempotency);
    }

    private String key() {
        clock.advance(Duration.ofSeconds(1));
        return "k-" + (++keys);
    }

    private void earn(String amount) {
        drivers.rideSale(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.RideSale(DRIVER, APP, "ride-" + keys, new BigDecimal(amount),
                BigDecimal.ZERO, WalletCommands.RidePayment.GATEWAY));
    }

    private void owe(String fee) {
        drivers.rideSale(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.RideSale(DRIVER, APP, "cash-" + keys, new BigDecimal(fee),
                new BigDecimal(fee), WalletCommands.RidePayment.CASH));
    }

    private JournalView subscription(String eventId, String payer) {
        return sales.sale(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.Sale(APP, "DRIVER_SUBSCRIPTION", eventId,
                new BigDecimal("100.00"), WalletCommands.SaleSource.EARNINGS, payer, List.of(
                new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.PLATFORM, null, new BigDecimal("40.00")),
                new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.FRANCHISE, "fr-1", new BigDecimal("60.00"))),
                "DRIVER_SUBSCRIPTION"));
    }

    private JournalView cashback(String key, String eventId, String reference) {
        return drivers.promotionCredit(FRANCHISE_SERVICE, key, "corr", new WalletCommands.PromotionCredit(DRIVER, APP,
                new BigDecimal("50.00"), reference, eventId));
    }

    private Money balance(AccountType type, String owner) {
        return ports.accounts.find(AccountKey.party(TENANT, type, owner)).map(Account::balance).orElse(Money.ZERO);
    }

    private java.util.Map<String, Object> metadata(JournalView journal) {
        return ports.journals.findById(UUID.fromString(journal.journalId())).orElseThrow().metadata();
    }

    private Money system(AccountType type) {
        return ports.accounts.find(AccountKey.system(TENANT, type, APP)).map(Account::balance).orElse(Money.ZERO);
    }

    @Test
    void earningsPayTheSubscriptionAndTheSharesAreSettledAtOnce() {
        earn("150.00");

        JournalView sale = subscription("driver-subscription:s1:2026-11-01", DRIVER);

        assertThat(balance(AccountType.DRIVER_EARNINGS, DRIVER)).isEqualTo(Money.of("50"));
        assertThat(balance(AccountType.DRIVER_DUES, DRIVER)).isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.FRANCHISE_EARNINGS, "fr-1")).as("the owner's share is payable now").isEqualTo(Money.of("60"));
        assertThat(system(AccountType.SYS_APP_REVENUE)).isEqualTo(Money.of("40"));
        assertThat(ports.journals.settlementStatus(UUID.fromString(sale.journalId()))).contains(SettlementStatus.SETTLED);
        assertThat(sale.subjectUserId()).isEqualTo(DRIVER);
        assertThat(metadata(sale)).containsEntry("source", "EARNINGS").containsEntry("earningsUsed", "100.00")
                .containsEntry("duesAdded", "0.00");
    }

    @Test
    void whatTheEarningsDoNotCoverBecomesDues() {
        earn("30.00");

        subscription("driver-subscription:s1:2026-11-02", DRIVER);

        assertThat(balance(AccountType.DRIVER_EARNINGS, DRIVER)).isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.DRIVER_DUES, DRIVER)).isEqualTo(Money.of("70"));
    }

    @Test
    void aSaleFromEarningsNamesItsDriverAndIsNotRefundedHere() {
        assertThatThrownBy(() -> subscription("driver-subscription:s1:2026-11-03", null)).isInstanceOf(WalletDomainException.class)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR);

        subscription("driver-subscription:s1:2026-11-04", DRIVER);
        assertThatThrownBy(() -> sales.saleRefund(FRANCHISE_SERVICE, key(), "corr", new WalletCommands.SaleRefund(APP,
                "driver-subscription:s1:2026-11-04", "refund-1", new BigDecimal("40.00"), List.of(
                new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.PLATFORM, null, new BigDecimal("40.00"))))))
                .isInstanceOf(WalletDomainException.class).hasMessageContaining("earnings");
    }

    @Test
    void theCashbackPaysOffDuesFirstAndIsPaidByThePlatform() {
        owe("70.00");

        JournalView credit = cashback("promotion-credit:e1", "driver-subscription-cashback:s1:2026-11-01", "DRIVER_SUBSCRIPTION_CASHBACK");

        assertThat(credit.journalType()).isEqualTo(JournalType.PROMOTION_CREDIT.name());
        assertThat(balance(AccountType.DRIVER_DUES, DRIVER)).isEqualTo(Money.of("20"));
        assertThat(balance(AccountType.DRIVER_EARNINGS, DRIVER)).isEqualTo(Money.ZERO);
        assertThat(system(AccountType.SYS_PROMOTION_EXPENSE)).isEqualTo(Money.of("50"));
        assertThat(metadata(credit)).containsEntry("duesRecovered", "50.00");

        cashback("promotion-credit:e2", "driver-subscription-cashback:s1:2026-11-02", "DRIVER_SUBSCRIPTION_CASHBACK");
        assertThat(balance(AccountType.DRIVER_DUES, DRIVER)).isEqualTo(Money.ZERO);
        assertThat(balance(AccountType.DRIVER_EARNINGS, DRIVER)).isEqualTo(Money.of("30"));
    }

    @Test
    void aRepeatedCashbackIsAReplayAndAnUnknownPromotionIsRefused() {
        JournalView first = cashback("promotion-credit:e1", "driver-subscription-cashback:s1:2026-11-01", "DRIVER_SUBSCRIPTION_CASHBACK");
        JournalView again = cashback("promotion-credit:e1", "driver-subscription-cashback:s1:2026-11-01", "DRIVER_SUBSCRIPTION_CASHBACK");

        assertThat(again.replayed()).isTrue();
        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(balance(AccountType.DRIVER_EARNINGS, DRIVER)).as("credited once").isEqualTo(Money.of("50"));
        assertThatThrownBy(() -> cashback("promotion-credit:e9", "e9", "BIRTHDAY")).isInstanceOf(WalletDomainException.class)
                .hasMessageContaining("reference");
    }

    @Test
    void anEarningsSaleIsNeverPendingAndItsJournalsHaveAStatementCategory() {
        SettlementSettings settings = new SettlementSettings(EnumSet.allOf(WalletCommands.SaleSource.class), Duration.ofDays(1));
        assertThat(settings.pending(WalletCommands.SaleSource.EARNINGS)).isFalse();
        assertThat(settings.pending(WalletCommands.SaleSource.GATEWAY)).isTrue();
        assertThat(StatementCategory.of(JournalType.PROMOTION_CREDIT)).isEqualTo(StatementCategory.PROMOTION);
        assertThat(AccountType.SYS_PROMOTION_EXPENSE.perApp()).isTrue();
    }
}
