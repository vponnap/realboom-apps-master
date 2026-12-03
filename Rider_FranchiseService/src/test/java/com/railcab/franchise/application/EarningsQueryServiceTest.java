package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.resilient.DownstreamUnavailableException;

/** "My earnings": which accounts a person may see, every amount from the wallet, other people's and organizations' franchises hidden. */
class EarningsQueryServiceTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private final WalletEarnings wallet = mock(WalletEarnings.class);
    private final FranchiseStore franchises = mock(FranchiseStore.class);
    private final EarningsQueryService service = new EarningsQueryService(wallet, franchises);

    private static FranchiseView franchise(String id, String owner) {
        return new FranchiseView(id, "RBM-" + id, "Name", owner, "ACTIVE", 5, 0, List.of());
    }

    private static WalletEarnings.Balance balance(EarningsOwnerType type, String id, String settled, String pending) {
        BigDecimal s = new BigDecimal(settled);
        return new WalletEarnings.Balance(type, id, "INR", s, new BigDecimal(pending), BigDecimal.ZERO, s);
    }

    @Test
    void anOwnerSeesEachFranchiseWithPendingApartFromAvailableAndNoEmptyAgentAccount() {
        when(franchises.list(A, "owner-1")).thenReturn(List.of(franchise("f1", "owner-1")));
        when(wallet.balance(A, EarningsOwnerType.AGENT, "owner-1")).thenReturn(balance(EarningsOwnerType.AGENT, "owner-1", "0", "0"));
        when(wallet.balance(A, EarningsOwnerType.FRANCHISE, "f1")).thenReturn(balance(EarningsOwnerType.FRANCHISE, "f1", "300", "50"));

        List<EarningsQueryUseCase.Account> accounts = service.myAccounts(A, "owner-1");

        assertThat(accounts).singleElement().satisfies(a -> {
            assertThat(a.ownerType()).isEqualTo(EarningsOwnerType.FRANCHISE);
            assertThat(a.franchiseCode()).isEqualTo("RBM-f1");
            assertThat(a.balance().pending()).isEqualByComparingTo("50");
            assertThat(a.balance().available()).isEqualByComparingTo("300");
        });
    }

    @Test
    void anAgentSeesTheirOwnAgentEarningsEvenWhenEmpty() {
        when(franchises.list(A, "agent-1")).thenReturn(List.of());
        when(wallet.balance(A, EarningsOwnerType.AGENT, "agent-1")).thenReturn(balance(EarningsOwnerType.AGENT, "agent-1", "0", "0"));

        assertThat(service.myAccounts(A, "agent-1")).extracting(EarningsQueryUseCase.Account::ownerId).containsExactly("agent-1");
    }

    @Test
    void theWalletBeingDownIsNotAnEmptyAnswer() {
        when(franchises.list(A, "agent-1")).thenReturn(List.of());
        when(wallet.balance(any(), any(), any())).thenThrow(new DownstreamUnavailableException("wallet-service",
                DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException("slow")));

        assertThatThrownBy(() -> service.myAccounts(A, "agent-1")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void entriesOfAFranchiseAreReadOnlyForItsOwnerInTheSessionsOrganization() {
        when(franchises.findIncludingClosed(A, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1")));
        when(franchises.findIncludingClosed(B, "f1")).thenReturn(Optional.empty());
        when(wallet.entries(any(), any(), any(), any(), any(), any(), any())).thenReturn(new Paging.Result<>(List.of(), 0, 20, 0));
        var ref = new EarningsQueryUseCase.AccountRef(EarningsOwnerType.FRANCHISE, "f1");

        service.myEntries(A, "owner-1", ref, EarningsState.PENDING, null, null, new Paging.Query(0, 20));
        verify(wallet).entries(A, EarningsOwnerType.FRANCHISE, "f1", EarningsState.PENDING, null, null, new Paging.Query(0, 20));

        assertKind(() -> service.myEntries(A, "agent-9", ref, null, null, null, new Paging.Query(0, 20)), FranchiseException.Kind.NOT_FOUND);
        assertKind(() -> service.myEntries(B, "owner-1", ref, null, null, null, new Paging.Query(0, 20)), FranchiseException.Kind.NOT_FOUND);
        assertKind(() -> service.myPayouts(A, "agent-9", ref, new Paging.Query(0, 20)), FranchiseException.Kind.NOT_FOUND);
        assertKind(() -> service.myEntries(A, "owner-1", new EarningsQueryUseCase.AccountRef(EarningsOwnerType.FRANCHISE, " "), null, null, null,
                new Paging.Query(0, 20)), FranchiseException.Kind.INVALID);
        verify(wallet, never()).payouts(any(), any(), any(), any());
    }

    @Test
    void theAgentAccountIsAlwaysTheCallersOwnAndAvailableIsTheDefault() {
        when(wallet.payouts(any(), any(), any(), any())).thenReturn(new Paging.Result<>(List.of(), 0, 20, 0));
        when(wallet.entries(any(), any(), any(), any(), any(), any(), any())).thenReturn(new Paging.Result<>(List.of(), 0, 20, 0));

        service.myPayouts(A, "agent-1", null, new Paging.Query(0, 20));
        service.myEntries(A, "agent-1", null, null, LocalDate.parse("2026-10-01"), null, new Paging.Query(0, 20));

        verify(wallet).payouts(A, EarningsOwnerType.AGENT, "agent-1", new Paging.Query(0, 20));
        verify(wallet).entries(A, EarningsOwnerType.AGENT, "agent-1", EarningsState.AVAILABLE, LocalDate.parse("2026-10-01"), null,
                new Paging.Query(0, 20));
        assertKind(() -> service.myEntries(A, "agent-1", null, null, LocalDate.parse("2026-10-02"), LocalDate.parse("2026-10-01"),
                new Paging.Query(0, 20)), FranchiseException.Kind.INVALID);
        assertKind(() -> service.myAccounts(A, " "), FranchiseException.Kind.INVALID);
    }

    private static void assertKind(Runnable call, FranchiseException.Kind kind) {
        assertThatThrownBy(call::run).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(kind);
    }
}
