package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.franchise.application.CommissionSettlementUseCase.Result;
import com.railcab.franchise.application.CommissionSettlementUseCase.Status;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.WalletPosting;

/** An event's earnings reach the wallet only when switched on, only for people, once, and never for a reversed event. */
class CommissionSettlementServiceTest {

    private static final String TENANT = "org-a";
    private static final String EVENT = "MARRIAGE_CONFIRMED:p1";

    private final LedgerStore ledger = mock(LedgerStore.class);
    private final WalletPosting wallet = mock(WalletPosting.class);

    private CommissionSettlementService service(boolean enabled) {
        return new CommissionSettlementService(ledger, wallet, new WalletProperties(enabled, "http://wallet", "franchise", new ResilienceProperties(5000, 3, 10, 20, 10, 50f, 30000)));
    }

    private static LedgerEntry entry(CommissionParty party, String ref, String amount, String reverses) {
        return new LedgerEntry("id-" + party + ref, TENANT, "f1", EVENT, "MARRIAGE_CONFIRMED", party, ref, new BigDecimal(amount), "INR", "plan", 1,
                Instant.parse("2026-11-04T00:00:00Z"), reverses);
    }

    private void booked(LedgerEntry... entries) {
        when(ledger.originalsOfEvent(TENANT, EVENT)).thenReturn(List.of(entries));
        when(ledger.entriesOfEvent(TENANT, EVENT)).thenReturn(List.of(entries));
    }

    @Test
    void doesNothingWhileWalletCreditsAreSwitchedOff() {
        Result result = service(false).settle(TENANT, "f1", EVENT, "APP");

        assertThat(result).isEqualTo(new Result(Status.DISABLED, 0, 0));
        verify(wallet, never()).creditShares(any(), any(), any(), any(), any());
    }

    @Test
    void creditsOnlyThePeopleAndLeavesThePlatformAndTaxInRevenue() {
        booked(entry(CommissionParty.OWNER, "owner-1", "2965.00", null), entry(CommissionParty.AGENT, "agent-1", "848.00", null),
                entry(CommissionParty.PLATFORM, "PLATFORM", "424.00", null), entry(CommissionParty.TAX, "TAX", "762.71", null));

        Result result = service(true).settle(TENANT, "f1", EVENT, "APP");

        assertThat(result).isEqualTo(new Result(Status.CREDITED, 2, 0));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WalletPosting.Share>> shares = ArgumentCaptor.forClass(List.class);
        verify(wallet).creditShares(org.mockito.ArgumentMatchers.eq(TENANT), org.mockito.ArgumentMatchers.eq("APP"), org.mockito.ArgumentMatchers.eq("f1"),
                org.mockito.ArgumentMatchers.eq(EVENT), shares.capture());
        assertThat(shares.getValue()).extracting(WalletPosting.Share::userId).containsExactly("owner-1", "agent-1");
        assertThat(shares.getValue()).extracting(WalletPosting.Share::party).containsExactly(CommissionParty.OWNER, CommissionParty.AGENT);
        assertThat(shares.getValue().get(0).amount()).isEqualByComparingTo("2965.00");
    }

    @Test
    void everyShareCarriesItsPartyPersonAndThePlanThatProducedItSoTheWalletCanTraceTheCredit() {
        booked(new LedgerEntry("e1", TENANT, "f1", EVENT, "MARRIAGE_CONFIRMED", CommissionParty.OWNER, "owner-1", new BigDecimal("100.00"), "INR",
                "plan-9", 4, Instant.parse("2026-11-04T00:00:00Z"), null));

        service(true).settle(TENANT, "f1", EVENT, "APP");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WalletPosting.Share>> shares = ArgumentCaptor.forClass(List.class);
        verify(wallet).creditShares(org.mockito.ArgumentMatchers.eq(TENANT), org.mockito.ArgumentMatchers.eq("APP"), org.mockito.ArgumentMatchers.eq("f1"),
                org.mockito.ArgumentMatchers.eq(EVENT), shares.capture());
        WalletPosting.Share share = shares.getValue().get(0);
        assertThat(share.userId()).isEqualTo("owner-1");
        assertThat(share.party()).isEqualTo(CommissionParty.OWNER);
        assertThat(share.planId()).isEqualTo("plan-9");
        assertThat(share.planVersion()).isEqualTo(4);
    }

    @Test
    void aShareBookedToARoleInsteadOfAPersonIsCountedNotCredited() {
        booked(entry(CommissionParty.OWNER, "owner-1", "100.00", null), entry(CommissionParty.AGENT, "AGENT", "40.00", null));

        Result result = service(true).settle(TENANT, "f1", EVENT, "APP");

        assertThat(result).isEqualTo(new Result(Status.CREDITED, 1, 1));
    }

    @Test
    void anEventWithNoPersonToPayCreditsNothing() {
        booked(entry(CommissionParty.PLATFORM, "PLATFORM", "100.00", null), entry(CommissionParty.AGENT, "AGENT", "10.00", null));

        Result result = service(true).settle(TENANT, "f1", EVENT, "APP");

        assertThat(result).isEqualTo(new Result(Status.NOTHING_TO_CREDIT, 0, 1));
        verify(wallet, never()).creditShares(any(), any(), any(), any(), any());
    }

    @Test
    void aReversedEventIsNotCredited() {
        LedgerEntry original = entry(CommissionParty.OWNER, "owner-1", "100.00", null);
        LedgerEntry reversal = entry(CommissionParty.OWNER, "owner-1", "-100.00", "id-OWNERowner-1");
        when(ledger.originalsOfEvent(TENANT, EVENT)).thenReturn(List.of(original));
        when(ledger.entriesOfEvent(TENANT, EVENT)).thenReturn(List.of(original, reversal));

        Result result = service(true).settle(TENANT, "f1", EVENT, "APP");

        assertThat(result.status()).isEqualTo(Status.NOTHING_TO_CREDIT);
        verify(wallet, never()).creditShares(any(), any(), any(), any(), any());
    }

    @Test
    void aWalletFailureReachesTheCallerSoItCanRetry() {
        booked(entry(CommissionParty.OWNER, "owner-1", "100.00", null));
        doThrow(new IllegalStateException("wallet down")).when(wallet).creditShares(any(), any(), any(), any(), any());

        assertThatThrownBy(() -> service(true).settle(TENANT, "f1", EVENT, "APP")).hasMessageContaining("wallet down");
    }
}
