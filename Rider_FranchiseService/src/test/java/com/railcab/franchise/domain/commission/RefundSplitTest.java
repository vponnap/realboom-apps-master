package com.railcab.franchise.domain.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;

/** A refund takes back the same fraction of every share, to the paisa, and never more than a share or the sale has left. */
class RefundSplitTest {

    private static LedgerEntry entry(String id, CommissionParty party, String amount) {
        return new LedgerEntry(id, "org-a", "f1", "MATRIMONY:SALE:pay-1", "MATRIMONY_SUBSCRIPTION", party, party.name(),
                new BigDecimal(amount), "INR", "plan-1", 1, Instant.parse("2026-11-08T10:00:00Z"), null);
    }

    /** A sale of 1000: platform 500, owner 300, agent 50, tax 150. */
    private static final List<LedgerEntry> SALE = List.of(entry("p", CommissionParty.PLATFORM, "500.00"),
            entry("o", CommissionParty.OWNER, "300.00"), entry("a", CommissionParty.AGENT, "50.00"), entry("t", CommissionParty.TAX, "150.00"));

    private static BigDecimal sum(Map<String, BigDecimal> parts) {
        return parts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void aPartRefundTakesTheSameFractionOfEveryShareIncludingTax() {
        Map<String, BigDecimal> parts = RefundSplit.split(SALE, Map.of(), new BigDecimal("400"));

        assertThat(parts).containsEntry("p", new BigDecimal("200.00")).containsEntry("o", new BigDecimal("120.00"))
                .containsEntry("a", new BigDecimal("20.00")).containsEntry("t", new BigDecimal("60.00"));
        assertThat(sum(parts)).isEqualByComparingTo("400");
    }

    @Test
    void roundingIsSettledSoThePartsAddUpToTheRefundExactly() {
        List<LedgerEntry> thirds = List.of(entry("x", CommissionParty.PLATFORM, "33.33"), entry("y", CommissionParty.OWNER, "33.33"),
                entry("z", CommissionParty.TAX, "33.34"));

        Map<String, BigDecimal> parts = RefundSplit.split(thirds, Map.of(), new BigDecimal("10.00"));

        assertThat(sum(parts)).isEqualByComparingTo("10.00");
        assertThat(parts.values()).allSatisfy(part -> assertThat(part.scale()).isEqualTo(2));
    }

    @Test
    void refundingWhatIsLeftGivesBackEveryRemainderWithNoRounding() {
        Map<String, BigDecimal> earlier = Map.of("p", new BigDecimal("-200.00"), "o", new BigDecimal("-120.00"),
                "a", new BigDecimal("-20.00"), "t", new BigDecimal("-60.00"));

        Map<String, BigDecimal> parts = RefundSplit.split(SALE, earlier, new BigDecimal("600"));

        assertThat(parts).containsEntry("p", new BigDecimal("300.00")).containsEntry("o", new BigDecimal("180.00"))
                .containsEntry("a", new BigDecimal("30.00")).containsEntry("t", new BigDecimal("90.00"));
    }

    @Test
    void moreThanTheSaleHasLeftIsRefused() {
        Map<String, BigDecimal> earlier = Map.of("p", new BigDecimal("500.00"), "o", new BigDecimal("300.00"));

        assertThatThrownBy(() -> RefundSplit.split(SALE, earlier, new BigDecimal("200.01")))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("200.00");
    }

    @Test
    void aRefundOfZeroOrLessIsRefused() {
        assertThatThrownBy(() -> RefundSplit.split(SALE, Map.of(), BigDecimal.ZERO)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> RefundSplit.split(SALE, Map.of(), null)).isInstanceOf(FranchiseException.class);
    }
}
