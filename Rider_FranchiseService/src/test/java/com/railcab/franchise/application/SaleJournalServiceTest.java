package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;

/** An event's own ledger entries become the sale's shares; a reversed event books nothing; a refused sale reverses the event. */
class SaleJournalServiceTest {

    private LedgerStore ledger;
    private WalletPosting wallet;
    private CommissionLedgerUseCase commissions;
    private SaleJournalService service;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerStore.class);
        wallet = mock(WalletPosting.class);
        commissions = mock(CommissionLedgerUseCase.class);
        service = new SaleJournalService(ledger, wallet, commissions);
    }

    private static LedgerEntry entry(CommissionParty party, String ref, String amount) {
        return new LedgerEntry("e-" + party, "org-a", "f1", "evt-1", "MARRIAGE_CONFIRMED", party, ref, new BigDecimal(amount), "INR",
                "plan-1", 1, Instant.parse("2026-11-08T10:00:00Z"), null);
    }

    @Test
    void everyEntryIsAShareAndARoleOnlyReferenceHasNoPerson() {
        List<LedgerEntry> entries = List.of(entry(CommissionParty.PLATFORM, "PLATFORM", "400"), entry(CommissionParty.OWNER, "owner-1", "300"),
                entry(CommissionParty.AGENT, "AGENT", "120"), entry(CommissionParty.TAX, "TAX", "180"));
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(entries);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(entries);

        assertThat(service.book("org-a", "evt-1", "MATRIMONY", "MARRIAGE_CONFIRMED", WalletPosting.SaleSource.GATEWAY, null))
                .isEqualTo(SaleJournalUseCase.Outcome.BOOKED);

        ArgumentCaptor<WalletPosting.Sale> sale = ArgumentCaptor.forClass(WalletPosting.Sale.class);
        verify(wallet).bookSale(eq("org-a"), sale.capture());
        assertThat(sale.getValue().gross()).isEqualByComparingTo("1000");
        assertThat(sale.getValue().requestType()).isEqualTo("MARRIAGE_CONFIRMED");
        // v2: the owner's share goes to the franchise (its id), an unattributed agent share stays unassigned (no id)
        assertThat(sale.getValue().shares()).extracting(WalletPosting.SaleShare::userId).containsExactly(null, "f1", null, null);
        assertThat(sale.getValue().shares()).extracting(WalletPosting.SaleShare::partyType).containsExactly(WalletPosting.PartyType.PLATFORM,
                WalletPosting.PartyType.FRANCHISE, WalletPosting.PartyType.AGENT, WalletPosting.PartyType.TAX);
    }

    @Test
    void theCollectionChannelReachesTheWalletSale_andIsAbsentWithoutOne() {
        List<LedgerEntry> entries = List.of(entry(CommissionParty.PLATFORM, "PLATFORM", "10"), entry(CommissionParty.PROVIDER, "drv-1", "90"));
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(entries);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(entries);

        service.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.CASH, null, "UPI");
        service.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.CASH, null);

        ArgumentCaptor<WalletPosting.Sale> sale = ArgumentCaptor.forClass(WalletPosting.Sale.class);
        verify(wallet, org.mockito.Mockito.times(2)).bookSale(eq("org-a"), sale.capture());
        assertThat(sale.getAllValues()).extracting(WalletPosting.Sale::channel).containsExactly("UPI", null);
        assertThat(sale.getAllValues()).extracting(WalletPosting.Sale::source)
                .containsOnly(WalletPosting.SaleSource.CASH);
    }

    @Test
    void aJournalThatKnowsNoChannelBooksTheSaleWithoutIt() {
        List<String> booked = new java.util.ArrayList<>();
        SaleJournalUseCase plain = (tenant, event, app, type, source, payer) -> {
            booked.add(event);
            return SaleJournalUseCase.Outcome.BOOKED;
        };

        assertThat(plain.book("org-a", "evt-9", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.CASH, null, "CASH"))
                .isEqualTo(SaleJournalUseCase.Outcome.BOOKED);
        assertThat(booked).containsExactly("evt-9");
    }

    @Test
    void eachPartyGetsItsV2PartyType() {
        List<LedgerEntry> entries = List.of(entry(CommissionParty.AGENT, "agent-1", "10"), entry(CommissionParty.REFERRER, "ref-1", "10"),
                entry(CommissionParty.MEMBER_CASHBACK, "mem-1", "10"), entry(CommissionParty.PROVIDER, "drv-1", "60"),
                entry(CommissionParty.CUSTOMER_POOL, "CUSTOMER_POOL", "10"));
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(entries);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(entries);

        service.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.GATEWAY, null);

        ArgumentCaptor<WalletPosting.Sale> sale = ArgumentCaptor.forClass(WalletPosting.Sale.class);
        verify(wallet).bookSale(eq("org-a"), sale.capture());
        assertThat(sale.getValue().shares()).containsExactly(
                new WalletPosting.SaleShare(CommissionParty.AGENT, "agent-1", new BigDecimal("10"), WalletPosting.PartyType.AGENT),
                new WalletPosting.SaleShare(CommissionParty.REFERRER, "ref-1", new BigDecimal("10"), WalletPosting.PartyType.USER),
                new WalletPosting.SaleShare(CommissionParty.MEMBER_CASHBACK, "mem-1", new BigDecimal("10"), WalletPosting.PartyType.USER),
                new WalletPosting.SaleShare(CommissionParty.PROVIDER, "drv-1", new BigDecimal("60"), WalletPosting.PartyType.PROVIDER),
                new WalletPosting.SaleShare(CommissionParty.CUSTOMER_POOL, null, new BigDecimal("10"), WalletPosting.PartyType.CUSTOMER_POOL));
    }

    @Test
    void anOwnerShareOfACompanyRunSaleStaysThePersons() {
        LedgerEntry owner = new LedgerEntry("e", "org-a", null, "evt-1", "X", CommissionParty.OWNER, "owner-1", BigDecimal.ONE, "INR",
                "p", 1, Instant.parse("2026-11-08T10:00:00Z"), null);

        assertThat(com.railcab.franchise.domain.commission.SaleShares.of(owner))
                .isEqualTo(new WalletPosting.SaleShare(CommissionParty.OWNER, "owner-1", BigDecimal.ONE, WalletPosting.PartyType.USER));
    }

    @Test
    void aReversedEventBooksNothing() {
        LedgerEntry original = entry(CommissionParty.PLATFORM, "PLATFORM", "100");
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(List.of(original));
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(List.of(original, original.reversal("r", "reversal:evt-1", Instant.now())));

        assertThat(service.book("org-a", "evt-1", "MATRIMONY", "X", WalletPosting.SaleSource.GATEWAY, null))
                .isEqualTo(SaleJournalUseCase.Outcome.REVERSED);
        verify(wallet, never()).bookSale(any(), any());
    }

    @Test
    void aSaleTheWalletRefusesForGoodReversesTheEventAndFails() {
        List<LedgerEntry> entries = List.of(entry(CommissionParty.PLATFORM, "PLATFORM", "15"), entry(CommissionParty.PROVIDER, "drv-1", "85"));
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(entries);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(entries);
        doThrow(new SaleRefusedException("INSUFFICIENT_BALANCE", "no money")).when(wallet).bookSale(any(), any());

        assertThatThrownBy(() -> service.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.WALLET, "rider-1"))
                .isInstanceOf(SaleRefusedException.class);
        verify(commissions).reverse("org-a", "evt-1");
    }
}
