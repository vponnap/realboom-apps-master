package com.railcab.wallet.application;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.CreditLot;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.TeamMember;
import com.railcab.wallet.domain.port.UserDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A manager sharing their wallet with their team: equal or different amounts, only to direct reports, all or nothing. */
class TeamWalletUseCaseTest {

    private static final String TENANT = "t1";
    private static final String MANAGER = "mgr-1";
    private static final String APP = "MATRIMONY";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-01T08:00:00Z"));
    private final InMemoryLedgerPorts ports = new InMemoryLedgerPorts();
    private final UserDirectory directory = mock(UserDirectory.class);
    private final AppPolicy appPolicy = mock(AppPolicy.class);
    private PostingService posting;
    private TeamWalletUseCase useCase;
    private int keys;

    @BeforeEach
    void setUp() {
        posting = new PostingService(ports.accounts, ports.journals, ports.lots, ports.holds,
                ports.outbox, new IdempotencyService(), clock, mock(PlatformTransactionManager.class));
        useCase = new TeamWalletUseCase(posting, directory, appPolicy, new IdempotencyService());
        when(directory.directReports(TENANT, MANAGER))
                .thenReturn(List.of(new TeamMember("asha", "Asha"), new TeamMember("bala", "Bala")));
        // the admin funds the manager
        posting.grant(new CommandContext(TENANT, "admin", "ADMIN", "admin", "fund", "h-fund", "c"), MANAGER, APP,
                Money.of("1000"), "budget");
    }

    private CallerIdentity manager() {
        return new CallerIdentity(MANAGER, "USER", List.of("USER"), List.of(APP), TENANT, false);
    }

    private static WalletCommands.TeamDistribution share(String... recipientAndAmount) {
        return new WalletCommands.TeamDistribution(APP, "team budget", IntStream.range(0, recipientAndAmount.length / 2)
                .mapToObj(i -> new WalletCommands.TeamDistributionItem(recipientAndAmount[2 * i], TestAmounts.dec(recipientAndAmount[2 * i + 1])))
                .toList());
    }

    private String key() {
        clock.advance(Duration.ofSeconds(1));
        return "k-" + (++keys);
    }

    private String balance(String user) {
        return ports.account(AccountKey.party(TENANT, AccountType.CUSTOMER_WALLET, user)).balance().toString();
    }

    private static Object errorCode(Throwable e) {
        return ((WalletDomainException) e).errorCode();
    }

    @Test
    void aManagerSharesEquallyOrDifferentlyInOneJournalAndLotsFollowTheMoney() {
        JournalView journal = useCase.distribute(manager(), key(), "corr", share("asha", "250.00", "bala", "100.00"));

        assertThat(balance(MANAGER)).isEqualTo("650.00");
        assertThat(balance("asha")).isEqualTo("250.00");
        assertThat(balance("bala")).isEqualTo("100.00");
        assertThat(journal.journalType()).isEqualTo("MEMBER_TRANSFER");
        assertThat(journal.totalAmount().value()).isEqualByComparingTo("350.00");
        assertThat(ports.lotsById.values().stream().map(CreditLot::remainingAmount).reduce(Money.ZERO, Money::plus).toString())
                .as("the lots still add up to the money in wallets").isEqualTo("1000.00");
    }

    @Test
    void creditsCascadeDownTheStructure() {
        useCase.distribute(manager(), key(), "corr", share("asha", "300.00"));
        when(directory.directReports(TENANT, "asha")).thenReturn(List.of(new TeamMember("chitra", "Chitra")));
        CallerIdentity asha = new CallerIdentity("asha", "USER", List.of("USER"), List.of(APP), TENANT, false);

        useCase.distribute(asha, key(), "corr", share("chitra", "120.00"));

        assertThat(balance("asha")).isEqualTo("180.00");
        assertThat(balance("chitra")).isEqualTo("120.00");
    }

    @Test
    void onlyDirectReportsCanReceive() {
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share("stranger", "10.00")))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo(WalletErrorCode.FORBIDDEN));
        assertThat(balance(MANAGER)).isEqualTo("1000.00");
    }

    @Test
    void shareMoreThanTheWalletHoldsAndNothingMoves() {
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share("asha", "600.00", "bala", "500.00")))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo(WalletErrorCode.INSUFFICIENT_BALANCE));
        assertThat(balance(MANAGER)).isEqualTo("1000.00");
        assertThat(ports.accountsById.values().stream().filter(a -> "asha".equals(a.ownerId()) || "bala".equals(a.ownerId()))
                .allMatch(a -> a.balance().isZero())).isTrue();
    }

    @Test
    void invalidRequestsAreRefused() {
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share())).isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share("asha", "10.00", "asha", "5.00")))
                .isInstanceOf(WalletDomainException.class).hasMessageContaining("only once");
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share(MANAGER, "10.00")))
                .isInstanceOf(WalletDomainException.class).hasMessageContaining("yourself");
        assertThatThrownBy(() -> useCase.distribute(manager(), key(), "corr", share("asha", "0")))
                .isInstanceOf(WalletDomainException.class);
    }

    @Test
    void aRetryWithTheSameKeyReplaysAndDoesNotAskTheDirectoryOrPayTwice() {
        String key = key();
        JournalView first = useCase.distribute(manager(), key, "corr", share("asha", "100.00"));
        Mockito.clearInvocations(directory);

        JournalView retry = useCase.distribute(manager(), key, "corr", share("asha", "100.00"));

        assertThat(retry.journalId()).isEqualTo(first.journalId());
        assertThat(retry.replayed()).isTrue();
        assertThat(balance("asha")).isEqualTo("100.00");
        verify(directory, never()).directReports(anyString(), anyString());
    }

    @Test
    void aServiceCallerCanNotShareAndAnOutageIsNotReadAsNoTeam() {
        CallerIdentity service = new CallerIdentity("SERVICE:x", "SERVICE", List.of("SERVICE"), null, TENANT, true);
        assertThatThrownBy(() -> useCase.distribute(service, key(), "corr", share("asha", "1.00")))
                .isInstanceOf(WalletDomainException.class);

        when(directory.directReports(any(), any()))
                .thenThrow(new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "down"));
        assertThatThrownBy(() -> useCase.team(manager())).isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(errorCode(e)).isEqualTo(WalletErrorCode.DOWNSTREAM_UNAVAILABLE));
    }
}
