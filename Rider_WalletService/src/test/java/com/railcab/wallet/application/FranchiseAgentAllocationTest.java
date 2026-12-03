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
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.LotSourceType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.StatementCategory;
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
 * FRANCHISE_AGENT_ALLOCATION (an agent's share of their franchise's wallet allocation, credited when they join): double entry
 * against the franchise allocation account, a new lot in the agent's one central wallet, idempotency, organization separation
 * and the input and app rules.
 */
class FranchiseAgentAllocationTest {

    private static final String TENANT_A = "org-a";
    private static final String TENANT_B = "org-b";
    private static final String APP = "BESTRIDE_RIDER_APP";
    private static final String AGENT = "agent-1";
    private static final String KEY = "FRANCHISE_AGENT:member-1";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-08T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final AppPolicy policy = mock(AppPolicy.class);
    private InternalWalletUseCase useCase;

    @BeforeEach
    void setUp() {
        PostingService posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
        WalletSettings settings = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1000"),
                Duration.ofMinutes(30), Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        useCase = new InternalWalletUseCase(posting, ports.holds, ports.links, policy, new IdempotencyService(),
                settings, clock, mock(PlatformTransactionManager.class));
    }

    private static CallerIdentity service(String tenant) {
        return new CallerIdentity("rider-franchise-service", null, List.of(), null, tenant, true);
    }

    private static WalletCommands.FranchiseAgentAllocation allocation(String user, String amount, String memberId) {
        return new WalletCommands.FranchiseAgentAllocation(user, APP, "franchise-1", memberId, TestAmounts.dec(amount));
    }

    private Money wallet(String tenant, String user) {
        return ports.accounts.find(AccountKey.party(tenant, AccountType.CUSTOMER_WALLET, user)).map(Account::balance).orElse(Money.ZERO);
    }

    private Money allocationAccount(String tenant) {
        return ports.accounts.find(AccountKey.system(tenant, AccountType.SYS_FRANCHISE_ALLOCATION, APP)).map(Account::balance)
                .orElse(Money.ZERO);
    }

    @Test
    void debitsTheFranchiseAllocationAccountAndCreditsTheAgentsCentralWalletWithANewLot() {
        JournalView view = useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "corr", allocation(AGENT, "4000.00", "member-1"));

        assertThat(view.journalType()).isEqualTo("FRANCHISE_AGENT_ALLOCATION");
        assertThat(view.replayed()).isFalse();
        assertThat(view.initiatedByRole()).isEqualTo("SERVICE");
        assertThat(wallet(TENANT_A, AGENT)).isEqualTo(Money.of("4000.00"));
        assertThat(allocationAccount(TENANT_A)).isEqualTo(Money.of("4000.00"));

        UUID journalId = UUID.fromString(view.journalId());
        List<LedgerEntry> entries = ports.journals.entries(journalId);
        assertThat(entries).hasSize(2);
        assertThat(entries).filteredOn(e -> e.direction() == Direction.DEBIT).singleElement()
                .satisfies(e -> assertThat(e.amount()).isEqualTo(Money.of("4000.00")));
        Journal journal = ports.journalsById.get(journalId);
        assertThat(journal.referenceType()).isEqualTo("FRANCHISE_AGENT");
        assertThat(journal.referenceId()).isEqualTo("member-1");
        assertThat(journal.subjectUserId()).isEqualTo(AGENT);
        assertThat(journal.tenantId()).isEqualTo(TENANT_A);
        assertThat(journal.metadata()).containsEntry("franchiseId", "franchise-1").containsEntry("memberId", "member-1");

        Account walletAccount = ports.accounts.find(AccountKey.party(TENANT_A, AccountType.CUSTOMER_WALLET, AGENT)).orElseThrow();
        List<CreditLot> lots = ports.lots.openLotsOldestFirst(walletAccount.id(), 0, 1000);
        assertThat(lots).singleElement().satisfies(l -> {
            assertThat(l.sourceType()).isEqualTo(LotSourceType.FRANCHISE_AGENT_ALLOCATION);
            assertThat(l.remainingAmount()).isEqualTo(Money.of("4000.00"));
        });
        verify(policy).requireEnabled(APP);
    }

    @Test
    void aRetryWithTheSameKeyReplaysTheFirstJournalAndTheSameKeyForAnotherAmountIsAConflict() {
        JournalView first = useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", allocation(AGENT, "4000", "member-1"));

        JournalView again = useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", allocation(AGENT, "4000", "member-1"));

        assertThat(again.journalId()).isEqualTo(first.journalId());
        assertThat(again.replayed()).isTrue();
        assertThat(ports.journalsById).hasSize(1);
        assertThatThrownBy(() -> useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", allocation(AGENT, "9999", "member-1")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_CONFLICT));
        assertThat(wallet(TENANT_A, AGENT)).isEqualTo(Money.of("4000"));
    }

    @Test
    void organizationsAreSeparate() {
        useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", allocation(AGENT, "4000", "member-1"));
        useCase.franchiseAgentAllocation(service(TENANT_B), KEY, "c", allocation(AGENT, "50", "member-1"));

        assertThat(wallet(TENANT_A, AGENT)).isEqualTo(Money.of("4000"));
        assertThat(wallet(TENANT_B, AGENT)).isEqualTo(Money.of("50"));
        assertThat(allocationAccount(TENANT_B)).isEqualTo(Money.of("50"));
    }

    @Test
    void aKeyEveryFieldAndAPositiveAmountAreRequiredBeforeAnythingIsPosted() {
        assertThatThrownBy(() -> useCase.franchiseAgentAllocation(service(TENANT_A), " ", "c", allocation(AGENT, "10", "m")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED));
        for (WalletCommands.FranchiseAgentAllocation bad : List.of(
                new WalletCommands.FranchiseAgentAllocation(null, APP, "f", "m", new BigDecimal("10")),
                new WalletCommands.FranchiseAgentAllocation(AGENT, " ", "f", "m", new BigDecimal("10")),
                new WalletCommands.FranchiseAgentAllocation(AGENT, APP, null, "m", new BigDecimal("10")),
                new WalletCommands.FranchiseAgentAllocation(AGENT, APP, "f", "", new BigDecimal("10")),
                new WalletCommands.FranchiseAgentAllocation(AGENT, APP, "f", "m", new BigDecimal("0")),
                new WalletCommands.FranchiseAgentAllocation(AGENT, APP, "f", "m", new BigDecimal("-5")))) {
            assertThatThrownBy(() -> useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", bad))
                    .as("%s", bad).isInstanceOf(WalletDomainException.class);
        }
        assertThat(ports.journalsById).isEmpty();
        verifyNoInteractions(policy);
    }

    @Test
    void aDisabledAppIsRefusedAndNothingIsPosted() {
        doThrow(new WalletDomainException(WalletErrorCode.APP_NOT_ENABLED, "off")).when(policy).requireEnabled(any());

        assertThatThrownBy(() -> useCase.franchiseAgentAllocation(service(TENANT_A), KEY, "c", allocation(AGENT, "10", "member-1")))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.APP_NOT_ENABLED));
        assertThat(ports.journalsById).isEmpty();
        assertThat(wallet(TENANT_A, AGENT)).isEqualTo(Money.ZERO);
    }

    @Test
    void theJournalTypeIsReversiblePostsToFrozenWalletsAndHasItsOwnStatementCategory() {
        assertThat(JournalType.FRANCHISE_AGENT_ALLOCATION.reversible()).isTrue();
        assertThat(JournalType.FRANCHISE_AGENT_ALLOCATION.blockedWhenFrozen()).isFalse();
        assertThat(StatementCategory.of(JournalType.FRANCHISE_AGENT_ALLOCATION)).isEqualTo(StatementCategory.FRANCHISE_ALLOCATION);
        assertThat(AccountType.SYS_FRANCHISE_ALLOCATION.normalSide()).isEqualTo(Direction.DEBIT);
    }
}
