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
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * FRANCHISE_COMMISSION: the shares of one franchise event credited to the people they belong to. Double entry against the
 * app's commission expense, a new lot per recipient, idempotency, organization separation, input and app rules.
 */
class FranchiseCommissionTest {

    private static final String TENANT_A = "org-a";
    private static final String TENANT_B = "org-b";
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-04T08:00:00Z"));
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
        return new CallerIdentity("rider-franchise-service", null, List.of(), null, tenant, true);
    }

    private static WalletCommands.FranchiseShare share(String user, String party, String amount) {
        return new WalletCommands.FranchiseShare(user, party, TestAmounts.dec(amount));
    }

    private static WalletCommands.FranchiseCommission event(String eventId, WalletCommands.FranchiseShare... shares) {
        return new WalletCommands.FranchiseCommission(APP, "fr-1", eventId, List.of(shares));
    }

    private Money wallet(String tenant, String user) {
        return ports.accounts.find(AccountKey.party(tenant, AccountType.CUSTOMER_WALLET, user)).map(Account::balance).orElse(Money.ZERO);
    }

    private Account expense(String tenant) {
        return ports.accounts.find(AccountKey.system(tenant, AccountType.SYS_COMMISSION_EXPENSE, APP)).orElseThrow();
    }

    private void assertLedgerBalances() {
        ports.journalsById.keySet().forEach(id -> {
            List<LedgerEntry> entries = ports.journals.entries(id);
            Money debits = entries.stream().filter(e -> e.direction() == Direction.DEBIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
            Money credits = entries.stream().filter(e -> e.direction() == Direction.CREDIT).map(LedgerEntry::amount).reduce(Money.ZERO, Money::plus);
            assertThat(debits).as("journal %s", id).isEqualTo(credits);
        });
        ports.accountsById.values().forEach(a -> {
            Money net = ports.entriesByJournal.values().stream().flatMap(List::stream).filter(e -> e.accountId().equals(a.id()))
                    .map(e -> e.direction() == a.normalSide() ? e.amount() : Money.ZERO.minus(e.amount())).reduce(Money.ZERO, Money::plus);
            assertThat(a.balance()).as("balance of %s", a.accountNo()).isEqualTo(net);
        });
    }

    @Test
    void creditsEachRecipientAndDebitsTheCommissionExpenseByTheTotal() {
        JournalView view = useCase.franchiseCommission(service(TENANT_A), "MARRIAGE_CONFIRMED:p1", "corr",
                event("MARRIAGE_CONFIRMED:p1", share("owner-1", "OWNER", "2965.00"), share("agent-1", "AGENT", "848.00")));

        assertThat(view.journalType()).isEqualTo("FRANCHISE_COMMISSION");
        assertThat(view.replayed()).isFalse();
        assertThat(wallet(TENANT_A, "owner-1")).isEqualTo(Money.of("2965.00"));
        assertThat(wallet(TENANT_A, "agent-1")).isEqualTo(Money.of("848.00"));
        assertThat(expense(TENANT_A).balance()).isEqualTo(Money.of("3813.00"));
        List<LedgerEntry> entries = ports.journals.entries(UUID.fromString(view.journalId()));
        assertThat(entries).hasSize(3);
        assertThat(ports.journalsById.get(UUID.fromString(view.journalId()))).satisfies(j -> {
            assertThat(j.referenceType()).isEqualTo("FRANCHISE_EVENT");
            assertThat(j.referenceId()).isEqualTo("MARRIAGE_CONFIRMED:p1");
            assertThat(j.tenantId()).isEqualTo(TENANT_A);
            assertThat(j.subjectUserId()).isNull();
        });
        assertLedgerBalances();
    }

    @Test
    void eachRecipientGetsANewLotOfTheirOwn() {
        useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100"), share("agent-1", "AGENT", "40")));

        UUID ownerWallet = ports.accounts.find(AccountKey.party(TENANT_A, AccountType.CUSTOMER_WALLET, "owner-1")).orElseThrow().id();
        List<CreditLot> lots = ports.lots.openLotsOldestFirst(ownerWallet, 0, 1000);
        assertThat(lots).singleElement().satisfies(l -> {
            assertThat(l.sourceType()).isEqualTo(LotSourceType.FRANCHISE_COMMISSION);
            assertThat(l.remainingAmount()).isEqualTo(Money.of("100"));
        });
    }

    @Test
    void aRecipientNamedTwiceGetsOneCreditWithTheSum() {
        JournalView view = useCase.franchiseCommission(service(TENANT_A), "k1", "c",
                event("e1", share("person-1", "OWNER", "100"), share("person-1", "AGENT", "25.50")));

        assertThat(wallet(TENANT_A, "person-1")).isEqualTo(Money.of("125.50"));
        assertThat(ports.journals.entries(UUID.fromString(view.journalId()))).hasSize(2);
        assertLedgerBalances();
    }

    @Test
    void aRetryWithTheSameKeyReturnsTheFirstJournalAndPostsNothingMore() {
        JournalView first = useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100")));
        int journals = ports.journalsById.size();

        JournalView again = useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100")));

        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(again.replayed()).isTrue();
        assertThat(ports.journalsById).hasSize(journals);
        assertThat(wallet(TENANT_A, "owner-1")).isEqualTo(Money.of("100"));
        assertLedgerBalances();
    }

    @Test
    void theSameKeyForDifferentSharesIsAConflict() {
        useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100")));

        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "999"))))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(wallet(TENANT_A, "owner-1")).isEqualTo(Money.of("100"));
    }

    @Test
    void anOrganizationsEventIsInvisibleToAnother_sameUserSameKeyIsSeparate() {
        useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100")));
        useCase.franchiseCommission(service(TENANT_B), "k1", "c", event("e1", share("owner-1", "OWNER", "40")));

        assertThat(wallet(TENANT_A, "owner-1")).isEqualTo(Money.of("100"));
        assertThat(wallet(TENANT_B, "owner-1")).isEqualTo(Money.of("40"));
        assertThat(expense(TENANT_A).id()).isNotEqualTo(expense(TENANT_B).id());
        assertThat(ports.journalsById.values()).extracting(j -> j.tenantId()).containsExactlyInAnyOrder(TENANT_A, TENANT_B);
        assertLedgerBalances();
    }

    @Test
    void shareAmountsThatAreNotPositiveAreRefusedBeforeAnythingIsPosted() {
        // a value that is not a number is refused at the web edge (WireAmountTest); blank arrives as a missing amount
        for (String bad : new String[]{"0", "0.00", "-5", "0.001", " "}) {
            assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k-" + bad, "c",
                    event("e1", share("owner-1", "OWNER", "10"), share("agent-1", "AGENT", bad)))).as(bad).isInstanceOf(WalletDomainException.class);
        }
        assertThat(ports.journalsById).isEmpty();
        verifyNoInteractions(policy);
    }

    @Test
    void aKeyAndEveryFieldAreRequiredAndTheNumberOfSharesIsBounded() {
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), null, "c", event("e1", share("o", "OWNER", "1"))))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k", "c", event(" ", share("o", "OWNER", "1")))).hasMessageContaining("eventId");
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k", "c", event("e1", share(" ", "OWNER", "1")))).hasMessageContaining("userId");
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k", "c", event("e1"))).hasMessageContaining("shares");
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k", "c",
                new WalletCommands.FranchiseCommission(APP, "fr-1", "e1", null))).hasMessageContaining("shares");
        WalletCommands.FranchiseShare[] many = IntStream.range(0, 21).mapToObj(i -> share("u" + i, "AGENT", "1")).toArray(WalletCommands.FranchiseShare[]::new);
        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k", "c", event("e1", many))).hasMessageContaining("between 1 and 20");
        assertThat(ports.journalsById).isEmpty();
    }

    @Test
    void aDisabledAppIsRefusedAndNothingIsPosted() {
        doThrow(new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "off")).when(policy).requireEnabled(APP);

        assertThatThrownBy(() -> useCase.franchiseCommission(service(TENANT_A), "k1", "c", event("e1", share("owner-1", "OWNER", "100"))))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.APP_NOT_ENABLED));
        assertThat(ports.journalsById).isEmpty();
        verify(policy).requireEnabled(APP);
    }

    @Test
    void theJournalTypeIsReversibleAndPostsEvenToAFrozenAccount() {
        assertThat(JournalType.FRANCHISE_COMMISSION.reversible()).isTrue();
        assertThat(JournalType.FRANCHISE_COMMISSION.blockedWhenFrozen()).isFalse();
    }

    @Test
    void theJournalKeepsEveryShareWithPartyPartyRefAndPlanSoAStatementLineCanBeTracedToTheFranchiseLedger() {
        JournalView view = useCase.franchiseCommission(service(TENANT_A), "ev-77", "c", event("ev-77",
                new WalletCommands.FranchiseShare("owner-1", "OWNER", new BigDecimal("100"), "plan-9", 3),
                new WalletCommands.FranchiseShare("agent-1", "AGENT", new BigDecimal("40"), "plan-9", 3),
                share("legacy-1", "REFERRER", "5")));

        var journal = ports.journalsById.get(UUID.fromString(view.journalId()));
        assertThat(journal.description()).isEqualTo("Franchise commission for event ev-77");
        assertThat(journal.referenceType()).isEqualTo("FRANCHISE_EVENT");
        assertThat(journal.referenceId()).isEqualTo("ev-77");
        assertThat(journal.metadata()).containsEntry("franchiseId", "fr-1");
        @SuppressWarnings("unchecked")
        List<java.util.Map<String, Object>> shares = (List<java.util.Map<String, Object>>) journal.metadata().get("shares");
        assertThat(shares).hasSize(3);
        assertThat(shares.get(0)).containsEntry("userId", "owner-1").containsEntry("party", "OWNER")
                .containsEntry("partyRef", "owner-1").containsEntry("amount", "100.00").containsEntry("planId", "plan-9")
                .containsEntry("planVersion", 3);
        assertThat(shares.get(2)).containsEntry("party", "REFERRER").doesNotContainKeys("planId", "planVersion");
    }

    @Test
    void aReplayOfTheSameEventCreditsNothingMoreAndKeepsOneJournalWithOneTrace() {
        useCase.franchiseCommission(service(TENANT_A), "k1", "c",
                event("ev-1", new WalletCommands.FranchiseShare("owner-1", "OWNER", new BigDecimal("100"), "plan-9", 3)));
        JournalView replay = useCase.franchiseCommission(service(TENANT_A), "k1", "c",
                event("ev-1", new WalletCommands.FranchiseShare("owner-1", "OWNER", new BigDecimal("100"), "plan-9", 3)));

        assertThat(replay.replayed()).isTrue();
        assertThat(wallet(TENANT_A, "owner-1")).isEqualTo(Money.of("100"));
        assertThat(ports.journalsById).hasSize(1);
    }
}
