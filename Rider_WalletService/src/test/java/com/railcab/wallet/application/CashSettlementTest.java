package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.UserDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** An administrator confirming cash received records an OFFLINE_SETTLEMENT for the collector, once, and never for nothing. */
class CashSettlementTest {

    private PostingService posting;
    private AppPolicy appPolicy;
    private AdminLedgerUseCase ledger;
    private final CallerIdentity admin = new CallerIdentity("admin-1", "ADMIN", List.of("ADMIN"), null, "default", false);

    @BeforeEach
    void setUp() {
        posting = mock(PostingService.class);
        appPolicy = mock(AppPolicy.class);
        when(posting.findReplay(any())).thenReturn(Optional.empty());
        ledger = new AdminLedgerUseCase(posting, mock(UserDirectory.class), appPolicy, new IdempotencyService());
    }

    @Test
    void theHandoverIsPostedAsASettlementForTheCollector() {
        ledger.settleCash(admin, "key-1", "c-1", new WalletCommands.SettleCash("agent-7", "MATRIMONY", new BigDecimal("500.00"), " cash at HQ "));

        verify(appPolicy).requireEnabled("MATRIMONY");
        verify(posting).offlineSettlement(any(), eq("agent-7"), eq("MATRIMONY"), eq(Money.of("500.00")), eq("CASH_HANDOVER"), eq("key-1"), eq("cash at HQ"));
    }

    @Test
    void aMissingKeyZeroAmountOrNoCollectorIsRefused() {
        assertThatThrownBy(() -> ledger.settleCash(admin, null, "c-1", new WalletCommands.SettleCash("agent-7", "MATRIMONY", new BigDecimal("500"), null)))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> ledger.settleCash(admin, "key-1", "c-1", new WalletCommands.SettleCash("agent-7", "MATRIMONY", new BigDecimal("0"), null)))
                .isInstanceOf(WalletDomainException.class);
        assertThatThrownBy(() -> ledger.settleCash(admin, "key-1", "c-1", new WalletCommands.SettleCash(" ", "MATRIMONY", new BigDecimal("10"), null)))
                .isInstanceOf(WalletDomainException.class);
        verify(posting, never()).offlineSettlement(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void aRepeatOfTheSameRequestReturnsTheEarlierPostingInsteadOfPostingAgain() {
        var earlier = mock(com.railcab.wallet.application.view.JournalView.class);
        when(posting.findReplay(any())).thenReturn(Optional.of(earlier));

        ledger.settleCash(admin, "key-1", "c-1", new WalletCommands.SettleCash("agent-7", "MATRIMONY", new BigDecimal("500"), null));

        verify(posting, never()).offlineSettlement(any(), any(), any(), any(), any(), any(), any());
    }
}
