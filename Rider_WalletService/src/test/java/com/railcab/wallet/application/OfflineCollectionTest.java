package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.FundingSource;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Money collected offline: held by the collector until the organization confirms it, never more than they hold. */
class OfflineCollectionTest {

    private static final String TENANT = "t1";
    private static final String COLLECTOR = "staff-1";
    private static final String APP = "MATRIMONY";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private PostingService posting;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
    }

    private CommandContext ctx(String key) {
        clock.advance(Duration.ofSeconds(1));
        return new CommandContext(TENANT, "svc", "SERVICE", "svc", key, "hash-" + key, "corr-" + key);
    }

    private CommandContext ctx() {
        return ctx("k-" + (++keys));
    }

    private String cashInHand() {
        return ports.account(AccountKey.party(TENANT, AccountType.COLLECTOR_CASH, COLLECTOR)).balance().toString();
    }

    @Test
    void collectedCashIsHeldByTheCollectorAndRecognisedAsRevenue() {
        JournalView journal = posting.offlineCollection(ctx(), COLLECTOR, APP, Money.of("1500"), "ONBOARDING_FEE", "p-1", "cash");

        assertThat(journal.journalType()).isEqualTo(JournalType.OFFLINE_COLLECTION.name());
        assertThat(cashInHand()).isEqualTo("1500.00");
        assertThat(ports.account(AccountKey.system(TENANT, AccountType.SYS_APP_REVENUE, APP)).balance().toString())
                .isEqualTo("1500.00");
    }

    @Test
    void aConfirmedHandoverMovesTheCashIntoTheOrganisationsReceivedCash() {
        posting.offlineCollection(ctx(), COLLECTOR, APP, Money.of("1500"), "ONBOARDING_FEE", "p-1", null);

        posting.offlineSettlement(ctx(), COLLECTOR, APP, Money.of("1500"), "ONBOARDING_FEE", "p-1", "confirmed by finance");

        assertThat(cashInHand()).isEqualTo("0.00");
        assertThat(ports.account(AccountKey.system(TENANT, AccountType.SYS_CASH_RECEIVED, APP)).balance().toString())
                .isEqualTo("1500.00");
    }

    @Test
    void aCollectorCanNotSettleMoreThanTheyHold() {
        posting.offlineCollection(ctx(), COLLECTOR, APP, Money.of("500"), "ONBOARDING_FEE", "p-1", null);

        assertThatThrownBy(() -> posting.offlineSettlement(ctx(), COLLECTOR, APP, Money.of("501"), "ONBOARDING_FEE", "p-1", null))
                .isInstanceOf(WalletDomainException.class)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE);
        assertThat(cashInHand()).isEqualTo("500.00");
    }

    @Test
    void aRetryWithTheSameKeyReturnsTheOriginalJournalAndPostsNothingTwice() {
        JournalView first = posting.offlineCollection(ctx("same"), COLLECTOR, APP, Money.of("1500"), "ONBOARDING_FEE", "p-1", null);

        JournalView retry = posting.offlineCollection(ctx("same"), COLLECTOR, APP, Money.of("1500"), "ONBOARDING_FEE", "p-1", null);

        assertThat(retry.journalId()).isEqualTo(first.journalId());
        assertThat(retry.replayed()).isTrue();
        assertThat(cashInHand()).isEqualTo("1500.00");
    }

    @Test
    void anAgentWithNoFloatCanLoadCreditsFromCashTakenFromTheCustomer() {
        Money noDailyCap = Money.of("1000000");

        posting.agentLoad(ctx(), COLLECTOR, "cust-1", APP, Money.of("500"), "cash at counter", noDailyCap,
                FundingSource.CASH_FROM_CUSTOMER);

        assertThat(cashInHand()).as("the agent now holds the customer's cash").isEqualTo("500.00");
        assertThat(ports.account(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, "cust-1")).balance().toString())
                .isEqualTo("500.00");
        assertThat(ports.accountsById.values().stream().noneMatch(a -> a.accountType() == AccountType.AGENT_FLOAT))
                .as("no float account was needed").isTrue();
    }

    @Test
    void theFloatPathStillNeedsFloat() {
        assertThatThrownBy(() -> posting.agentLoad(ctx(), COLLECTOR, "cust-1", APP, Money.of("500"), null, Money.of("1000000")))
                .isInstanceOf(WalletDomainException.class);
    }

    @Test
    void cashTakenForALoadIsLaterHandedOverThroughASettlement() {
        posting.agentLoad(ctx(), COLLECTOR, "cust-1", APP, Money.of("500"), null, Money.of("1000000"),
                FundingSource.CASH_FROM_CUSTOMER);

        posting.offlineSettlement(ctx(), COLLECTOR, APP, Money.of("500"), "AGENT_LOAD", "j-1", "handed to finance");

        assertThat(cashInHand()).isEqualTo("0.00");
    }
}
