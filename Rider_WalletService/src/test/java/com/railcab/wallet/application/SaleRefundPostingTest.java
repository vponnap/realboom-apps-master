package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** SALE_REFUND: all or part of a booked sale given back, every share in the parts the caller names. */
class SaleRefundPostingTest {

    private static final String TENANT = "t1";
    private static final String APP = "MATRIMONY";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private PostingService posting;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
    }

    private CommandContext ctx(String tenant) {
        clock.advance(Duration.ofSeconds(1));
        String key = "k-" + (++keys);
        return new CommandContext(tenant, "SERVICE:franchise", "SERVICE", "SERVICE", key, "hash-" + key, "corr-" + key);
    }

    private Account system(AccountType type) {
        return ports.accounts.find(AccountKey.system(TENANT, type, APP)).orElseThrow();
    }

    private Account wallet(String userId) {
        return ports.accounts.find(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, userId)).orElseThrow();
    }

    /** A gateway sale of 100: platform 40, owner 30, agent (no person) 12, tax 18. */
    private JournalView gatewaySale() {
        return posting.sale(ctx(TENANT), new WalletCommands.Sale(APP, "MATRIMONY_SUBSCRIPTION", "sale-1", new BigDecimal("100.00"),
                WalletCommands.SaleSource.GATEWAY, null, List.of()), Money.of("100"), List.of(
                line(WalletCommands.SaleParty.PLATFORM, null, "40"),
                line(WalletCommands.SaleParty.OWNER, "owner-1", "30"),
                line(WalletCommands.SaleParty.AGENT, null, "12"),
                line(WalletCommands.SaleParty.TAX, null, "18")));
    }

    private static PostingService.SaleLine line(WalletCommands.SaleParty party, String userId, String amount) {
        return new PostingService.SaleLine(party, userId, Money.of(amount));
    }

    private JournalView refund(String tenant, String refundId, String amount, List<PostingService.SaleLine> lines) {
        return posting.saleRefund(ctx(tenant), new WalletCommands.SaleRefund(APP, "sale-1", refundId, new BigDecimal(amount), List.of()),
                Money.of(amount), lines);
    }

    private static List<PostingService.SaleLine> half() {
        return List.of(line(WalletCommands.SaleParty.PLATFORM, null, "20"), line(WalletCommands.SaleParty.OWNER, "owner-1", "15"),
                line(WalletCommands.SaleParty.AGENT, null, "6"), line(WalletCommands.SaleParty.TAX, null, "9"));
    }

    @Test
    void aPartRefundTakesEachShareBackInOneBalancedJournalAndReturnsItToGatewayClearing() {
        gatewaySale();

        JournalView refunded = refund(TENANT, "refund-1", "50", half());

        assertThat(refunded.journalType()).isEqualTo("SALE_REFUND");
        assertThat(system(AccountType.SYS_APP_REVENUE).balance()).isEqualTo(Money.of("20"));
        assertThat(system(AccountType.SYS_TAX_PAYABLE).balance()).isEqualTo(Money.of("9"));
        assertThat(system(AccountType.SYS_UNASSIGNED_SHARES).balance()).isEqualTo(Money.of("6"));
        assertThat(wallet("owner-1").balance()).isEqualTo(Money.of("15"));
        Journal journal = ports.journalsById.values().stream().filter(j -> j.type() == JournalType.SALE_REFUND).findFirst().orElseThrow();
        List<LedgerEntry> entries = ports.journals.entries(journal.id());
        Money debits = entries.stream().filter(e -> e.direction() == Direction.DEBIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
        Money credits = entries.stream().filter(e -> e.direction() == Direction.CREDIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
        assertThat(debits).isEqualTo(credits);
        assertThat(journal.metadata()).containsEntry("refundEventId", "refund-1").containsEntry("saleEventId", "sale-1");
        // the owner's lot from the sale is reduced, so the refunded half can no longer be spent
        assertThat(ports.lots.lotsBySourceJournal(gatewaySaleJournal().id()))
                .singleElement().satisfies(lot -> assertThat(lot.remainingAmount()).isEqualTo(Money.of("15")));
    }

    private Journal gatewaySaleJournal() {
        return ports.journalsById.values().stream().filter(j -> j.type() == JournalType.SALE).findFirst().orElseThrow();
    }

    @Test
    void moreThanIsLeftAfterEarlierRefundsIsRefused() {
        gatewaySale();
        refund(TENANT, "refund-1", "50", half());
        refund(TENANT, "refund-2", "50", half());

        assertThatThrownBy(() -> refund(TENANT, "refund-3", "1", List.of(line(WalletCommands.SaleParty.PLATFORM, null, "1"))))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));
        assertThat(system(AccountType.SYS_APP_REVENUE).balance()).isEqualTo(Money.ZERO);
    }

    @Test
    void aShareTheSaleNeverCreditedIsRefused() {
        gatewaySale();

        assertThatThrownBy(() -> refund(TENANT, "refund-1", "10", List.of(line(WalletCommands.SaleParty.REFERRER, "someone", "10"))))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR));
    }

    @Test
    void aShareThePersonAlreadySpentIsRefusedBeforeAnythingIsWritten() {
        gatewaySale();
        CreditLot lot = ports.lots.lotsBySourceJournal(gatewaySaleJournal().id()).get(0);
        ports.lots.updateLot(lot.withRemaining(Money.of("5")));

        assertThatThrownBy(() -> refund(TENANT, "refund-1", "50", half()))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));
        assertThat(ports.journalsById.values()).noneMatch(j -> j.type() == JournalType.SALE_REFUND);
    }

    @Test
    void anOfflineSaleRefundLowersTheCashTheCollectorHolds() {
        posting.sale(ctx(TENANT), new WalletCommands.Sale(APP, "ONBOARDING_FEE", "sale-1", new BigDecimal("80.00"),
                WalletCommands.SaleSource.OFFLINE, "ops-1", List.of()), Money.of("80"), List.of(line(WalletCommands.SaleParty.PLATFORM, null, "80")));

        refund(TENANT, "refund-1", "30", List.of(line(WalletCommands.SaleParty.PLATFORM, null, "30")));

        assertThat(ports.journals.offlineSalesHeldBy(TENANT, APP, "ops-1")).isEqualTo(Money.of("50"));
        assertThat(system(AccountType.SYS_OFFLINE_SALES).balance()).isEqualTo(Money.of("50"));
    }

    @Test
    void anotherOrganizationCannotRefundTheSale() {
        gatewaySale();

        assertThatThrownBy(() -> refund("t2", "refund-1", "50", half()))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        assertThat(system(AccountType.SYS_APP_REVENUE).balance()).isEqualTo(Money.of("40"));
    }

    @Test
    void aSaleWithRefundsCanNoLongerBeReversedWhole() {
        JournalView sale = gatewaySale();
        refund(TENANT, "refund-1", "50", half());

        assertThatThrownBy(() -> posting.reverse(ctx(TENANT), UUID.fromString(sale.journalId()), "mistake"))
                .isInstanceOf(WalletDomainException.class)
                .hasMessageContaining("refunds");
    }
}
