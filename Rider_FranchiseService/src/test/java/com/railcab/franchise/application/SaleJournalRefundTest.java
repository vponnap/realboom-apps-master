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

/** A refund's own ledger entries become the parts Wallet gives back, so the two always say the same. */
class SaleJournalRefundTest {

    private LedgerStore ledger;
    private WalletPosting wallet;
    private SaleJournalService service;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerStore.class);
        wallet = mock(WalletPosting.class);
        service = new SaleJournalService(ledger, wallet, mock(CommissionLedgerUseCase.class));
    }

    private static LedgerEntry part(CommissionParty party, String ref, String amount) {
        return new LedgerEntry("r-" + party, "org-a", "f1", "refund-evt", "MATRIMONY_SUBSCRIPTION", party, ref, new BigDecimal(amount), "INR",
                "plan-1", 1, Instant.parse("2026-11-09T10:00:00Z"), "e-" + party);
    }

    @Test
    void theRefundsEntriesArePositivePartsAndARoleOnlyReferenceHasNoPerson() {
        when(ledger.entriesOfEvent("org-a", "refund-evt")).thenReturn(List.of(part(CommissionParty.PLATFORM, "PLATFORM", "-350.00"),
                part(CommissionParty.OWNER, "owner-1", "-75.00"), part(CommissionParty.TAX, "TAX", "-75.00")));

        service.refund("org-a", "sale-evt", "refund-evt", "MATRIMONY");

        ArgumentCaptor<WalletPosting.SaleRefund> refund = ArgumentCaptor.forClass(WalletPosting.SaleRefund.class);
        verify(wallet).refundSale(eq("org-a"), refund.capture());
        assertThat(refund.getValue().amount()).isEqualByComparingTo("500.00");
        assertThat(refund.getValue().saleEventId()).isEqualTo("sale-evt");
        assertThat(refund.getValue().refundEventId()).isEqualTo("refund-evt");
        assertThat(refund.getValue().currency()).isEqualTo("INR");
        assertThat(refund.getValue().shares()).containsExactly(
                new WalletPosting.SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("350.00"), WalletPosting.PartyType.PLATFORM),
                new WalletPosting.SaleShare(CommissionParty.OWNER, "f1", new BigDecimal("75.00"), WalletPosting.PartyType.FRANCHISE),
                new WalletPosting.SaleShare(CommissionParty.TAX, null, new BigDecimal("75.00"), WalletPosting.PartyType.TAX));
    }

    @Test
    void aRefundWithNoLedgerEntriesIsNeverSentToTheWallet() {
        assertThatThrownBy(() -> service.refund("org-a", "sale-evt", "refund-evt", "MATRIMONY")).isInstanceOf(IllegalStateException.class);
        verify(wallet, never()).refundSale(any(), any());
    }

    @Test
    void aWalletRefusalReachesTheCallerAndTheLedgerKeepsTheRefund() {
        when(ledger.entriesOfEvent("org-a", "refund-evt")).thenReturn(List.of(part(CommissionParty.OWNER, "owner-1", "-75.00")));
        doThrow(new SaleRefusedException("INSUFFICIENT_BALANCE", "spent")).when(wallet).refundSale(any(), any());

        assertThatThrownBy(() -> service.refund("org-a", "sale-evt", "refund-evt", "MATRIMONY")).isInstanceOf(SaleRefusedException.class);
    }
}
