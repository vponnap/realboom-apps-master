package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.commission.WalletPosting.BookedSale;
import com.railcab.franchise.domain.commission.WalletPosting.SaleShare;

/** The ledger against Wallet's one journal per sale: matched, not in Wallet (old credit), or different, and why. */
class SaleJournalCheckServiceTest {

    private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-11-08T00:00:00Z");

    private LedgerStore ledger;
    private WalletPosting wallet;
    private SaleJournalCheckService service;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerStore.class);
        wallet = mock(WalletPosting.class);
        service = new SaleJournalCheckService(ledger, wallet);
    }

    private static LedgerEntry entry(String event, CommissionParty party, String ref, String amount, String reverses) {
        return new LedgerEntry(event + "-" + party + (reverses == null ? "" : "-r"), "org-a", "f1", reverses == null ? event : "reversal:" + event,
                "MARRIAGE_CONFIRMED", party, ref, new BigDecimal(amount), "INR", "plan-1", 1, FROM.plusSeconds(60), reverses);
    }

    private void ledgerHolds(LedgerEntry... entries) {
        when(ledger.search(eq("org-a"), any(), any())).thenReturn(new Paging.Result<>(List.of(entries), 0, 100, entries.length));
    }

    @Test
    void anEventWithTheSameSharesMatchesAndOneCreditedTheOldWayIsNotInWallet() {
        ledgerHolds(entry("e1", CommissionParty.PLATFORM, "PLATFORM", "300", null), entry("e1", CommissionParty.OWNER, "owner-1", "200", null),
                entry("e2", CommissionParty.PLATFORM, "PLATFORM", "50", null));
        when(wallet.bookedSales(eq("org-a"), any())).thenReturn(List.of(new BookedSale("e1", "MARRIAGE_CONFIRMED", "POSTED", new BigDecimal("500.00"),
                List.of(new SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("300.00")),
                        new SaleShare(CommissionParty.OWNER, "f1", new BigDecimal("200.00"))))));

        SaleJournalCheckService.Report report = service.check("org-a", FROM, TO);

        assertThat(report.checked()).isEqualTo(2);
        assertThat(report.matched()).isEqualTo(1);
        assertThat(report.notInWallet()).isEqualTo(1);
        assertThat(report.different()).isZero();
        assertThat(report.events()).extracting(SaleJournalCheckService.EventCheck::eventId).containsExactly("e2");
    }

    @Test
    void aDifferentShareOrPersonIsReportedWithTheAmounts() {
        ledgerHolds(entry("e1", CommissionParty.PLATFORM, "PLATFORM", "300", null), entry("e1", CommissionParty.OWNER, "owner-1", "200", null));
        when(wallet.bookedSales(eq("org-a"), any())).thenReturn(List.of(new BookedSale("e1", "MARRIAGE_CONFIRMED", "POSTED", new BigDecimal("500.00"),
                List.of(new SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("310.00")),
                        new SaleShare(CommissionParty.OWNER, "owner-2", new BigDecimal("190.00"))))));

        SaleJournalCheckService.EventCheck check = service.check("org-a", FROM, TO).events().get(0);

        assertThat(check.outcome()).isEqualTo(SaleJournalCheckService.Outcome.DIFFERENT);
        assertThat(check.differences()).contains("PLATFORM/-: 310.00 in Wallet, 300.00 in the ledger",
                "OWNER/f1: 0 in Wallet, 200.00 in the ledger", "OWNER/owner-2: 190.00 in Wallet, 0 in the ledger");
    }

    @Test
    void aReversedEventMustNotStayPostedInWallet() {
        ledgerHolds(entry("e1", CommissionParty.PLATFORM, "PLATFORM", "100", null), entry("e1", CommissionParty.PLATFORM, "PLATFORM", "-100", "e1-PLATFORM"));
        when(wallet.bookedSales(eq("org-a"), any())).thenReturn(List.of(new BookedSale("e1", "MARRIAGE_CONFIRMED", "POSTED", new BigDecimal("100.00"),
                List.of(new SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("100.00"))))));

        assertThat(service.check("org-a", FROM, TO).events().get(0).differences()).containsExactly("reversed in the ledger but still posted in Wallet");

        when(wallet.bookedSales(eq("org-a"), any())).thenReturn(List.of());
        assertThat(service.check("org-a", FROM, TO).matched()).isEqualTo(1);
    }

    @Test
    void theWindowMustRunForward() {
        assertThatThrownBy(() -> service.check("org-a", TO, FROM)).isInstanceOf(FranchiseException.class);
    }
}
