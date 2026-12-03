package com.railcab.franchise.domain.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;

/** The day comparison on its own: a matching day, each kind of mismatch, reversals and sales split on another day. */
class SaleReconcilerTest {

    private static final String RIDE = "RIDE_COMPLETED";
    private static final Instant AT = Instant.parse("2026-11-09T10:00:00Z");

    private static LedgerEntry entry(String event, CommissionParty party, String ref, String amount) {
        return new LedgerEntry(event + party, "org-a", "f1", event, RIDE, party, ref, new BigDecimal(amount), "INR", "plan-1", 1, AT, null);
    }

    private static SaleSplit franchise(String event, String platform, String provider) {
        return SaleSplit.fromLedger(List.of(entry(event, CommissionParty.PLATFORM, "PLATFORM", platform),
                entry(event, CommissionParty.PROVIDER, "driver-1", provider)), false);
    }

    private static SaleSplit wallet(String event, String gross, String platform, String provider, String status) {
        return SaleSplit.fromWallet(new WalletSaleJournals.Sale(event, RIDE, status, new BigDecimal(gross),
                List.of(new WalletSaleJournals.Share("PLATFORM", null, new BigDecimal(platform)),
                        new WalletSaleJournals.Share("PROVIDER", "driver-1", new BigDecimal(provider)))));
    }

    @Test
    void aDayWhereEverySaleAgreesHasNoMismatchAndTotalsPerVertical() {
        SaleSplit f = franchise("e1", "10.00", "90.00");
        SaleSplit w = wallet("e1", "100", "10", "90", "POSTED");

        SaleReconciler.Result result = SaleReconciler.reconcile(List.of(f), Map.of("e1", w), List.of(w), Set.of(), false);

        assertThat(result.agrees()).isTrue();
        assertThat(result.matched()).isEqualTo(1);
        assertThat(result.verticals()).singleElement().satisfies(v -> {
            assertThat(v.vertical()).isEqualTo(RIDE);
            assertThat(v.franchiseCount()).isEqualTo(1);
            assertThat(v.walletCount()).isEqualTo(1);
            assertThat(v.franchiseGross()).isEqualByComparingTo("100");
            assertThat(v.walletGross()).isEqualByComparingTo("100");
            assertThat(v.mismatched()).isZero();
        });
    }

    @Test
    void theOwnerShareIsBookedToTheFranchiseNotTheOwnerPerson() {
        SaleSplit f = SaleSplit.fromLedger(List.of(entry("e1", CommissionParty.OWNER, "owner-user", "30"),
                entry("e1", CommissionParty.PLATFORM, "PLATFORM", "70")), false);
        SaleSplit w = SaleSplit.fromWallet(new WalletSaleJournals.Sale("e1", RIDE, "POSTED", new BigDecimal("100"),
                List.of(new WalletSaleJournals.Share("OWNER", "f1", new BigDecimal("30")),
                        new WalletSaleJournals.Share("PLATFORM", null, new BigDecimal("70")))));

        assertThat(SaleReconciler.compare(f, w)).isNull();
    }

    @Test
    void aSaleWalletNeverBookedIsMissingInWallet() {
        SaleReconciler.Result result = SaleReconciler.reconcile(List.of(franchise("e1", "10", "90")), Map.of(), List.of(), Set.of(), false);

        assertThat(result.mismatches()).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo(MismatchType.MISSING_IN_WALLET);
            assertThat(m.franchiseGross()).isEqualByComparingTo("100");
            assertThat(m.walletGross()).isNull();
        });
    }

    @Test
    void aWalletSaleFranchiseHasOnNoDayIsMissingInFranchiseButOneSplitOnAnotherDayIsNot() {
        SaleSplit orphan = wallet("w1", "50", "5", "45", "POSTED");
        SaleSplit splitYesterday = wallet("w2", "50", "5", "45", "POSTED");
        SaleSplit reversedOrphan = wallet("w3", "50", "5", "45", "REVERSED");

        SaleReconciler.Result result = SaleReconciler.reconcile(List.of(), Map.of(), List.of(orphan, splitYesterday, reversedOrphan),
                Set.of("w2"), false);

        assertThat(result.mismatches()).singleElement().satisfies(m -> {
            assertThat(m.eventId()).isEqualTo("w1");
            assertThat(m.type()).isEqualTo(MismatchType.MISSING_IN_FRANCHISE);
        });
        assertThat(result.verticals().get(0).walletCount()).isEqualTo(3);
    }

    @Test
    void aDifferentGrossIsAnAmountDifference() {
        SaleSplit w = wallet("e1", "120", "30", "90", "POSTED");

        SaleReconciler.Result result = SaleReconciler.reconcile(List.of(franchise("e1", "10", "90")), Map.of("e1", w), List.of(w), Set.of(), false);

        assertThat(result.mismatches()).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo(MismatchType.AMOUNT_DIFFERS);
            assertThat(m.detail()).contains("gross 120.00 in Wallet, 100.00 in Franchise");
        });
    }

    @Test
    void theSameGrossSharedDifferentlyIsASplitDifference() {
        SaleSplit w = wallet("e1", "100", "20", "80", "POSTED");

        SaleReconciler.Result result = SaleReconciler.reconcile(List.of(franchise("e1", "10", "90")), Map.of("e1", w), List.of(w), Set.of(), false);

        assertThat(result.mismatches()).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo(MismatchType.SPLIT_DIFFERS);
            assertThat(m.detail()).contains("PLATFORM/-: 20.00 in Wallet, 10.00 in Franchise");
        });
    }

    @Test
    void aReversalOnBothSidesAgreesAndOnOneSideOnlyIsAnAmountDifference() {
        SaleSplit reversedInFranchise = SaleSplit.fromLedger(List.of(entry("e1", CommissionParty.PLATFORM, "PLATFORM", "100")), true);
        SaleSplit reversedInWallet = wallet("e1", "100", "100", "0", "REVERSED");
        SaleSplit postedInWallet = wallet("e1", "100", "100", "0", "POSTED");

        assertThat(SaleReconciler.compare(reversedInFranchise, reversedInWallet)).isNull();
        assertThat(SaleReconciler.compare(reversedInFranchise, null)).as("a reversed sale Wallet never booked").isNull();
        assertThat(SaleReconciler.compare(reversedInFranchise, postedInWallet).type()).isEqualTo(MismatchType.AMOUNT_DIFFERS);
        assertThat(SaleReconciler.compare(franchise("e1", "100", "0"), reversedInWallet).detail()).contains("reversed in Wallet");
    }
}
