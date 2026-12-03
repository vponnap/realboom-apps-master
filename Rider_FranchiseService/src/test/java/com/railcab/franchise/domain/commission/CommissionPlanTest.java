package com.railcab.franchise.domain.commission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;

/** What makes a commission plan valid, when it applies, and how an entry is reversed. */
class CommissionPlanTest {

    private static final LocalDate FROM = LocalDate.parse("2026-01-01");

    private static CommissionPlan plan(LocalDate from, LocalDate to, BigDecimal gst, RoundingMode mode, CommissionParty remainder, PlanLine... lines) {
        return new CommissionPlan("p", "org", "RIDE", 1, from, to, gst, true, mode, remainder, List.of(lines));
    }

    private static CommissionPlan valid() {
        return plan(FROM, null, new BigDecimal("0.18"), RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 9000));
    }

    @Test
    void aPlanAppliesFromItsFirstDayAndThroughItsLastWhenItHasOne() {
        CommissionPlan open = valid();
        CommissionPlan closed = plan(FROM, LocalDate.parse("2026-06-30"), BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.OWNER, 10_000));

        assertThat(open.appliesOn(LocalDate.parse("2025-12-31"))).isFalse();
        assertThat(open.appliesOn(FROM)).isTrue();
        assertThat(open.appliesOn(LocalDate.parse("2099-01-01"))).isTrue();
        assertThat(closed.appliesOn(LocalDate.parse("2026-06-30"))).isTrue();
        assertThat(closed.appliesOn(LocalDate.parse("2026-07-01"))).isFalse();
    }

    @Test
    void linesThatDoNotAddUpToTenThousandBasisPointsAreRefused() {
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 8000)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("add up to 10000").hasMessageContaining("9000");
    }

    @Test
    void theRemainderPartyNeedsALine() {
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.AGENT,
                new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 9000)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("remainder party");
    }

    @Test
    void aPartyMayAppearOnlyOnceAndNotWithNegativeBasisPoints() {
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.OWNER, 5000), new PlanLine(CommissionParty.OWNER, 5000)))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.PLATFORM, -1), new PlanLine(CommissionParty.OWNER, 10_001)))
                .isInstanceOf(FranchiseException.class);
    }

    @Test
    void theReferrerLineOfAPlanMustBeZeroBecauseTheRateComesFromTheReferralPlan() {
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.REFERRER, 100), new PlanLine(CommissionParty.OWNER, 9900)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("referral plan");
    }

    @Test
    void aMinimumAboveTheMaximumIsRefused() {
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.HALF_UP, CommissionParty.OWNER,
                new PlanLine(CommissionParty.PLATFORM, 1000, new BigDecimal("5"), new BigDecimal("1")), new PlanLine(CommissionParty.OWNER, 9000)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("minimum");
    }

    @Test
    void theHeaderOfAPlanIsChecked() {
        PlanLine owner = new PlanLine(CommissionParty.OWNER, 10_000);
        assertThatThrownBy(() -> new CommissionPlan("", "org", "RIDE", 1, FROM, null, BigDecimal.ZERO, true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(owner))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new CommissionPlan("p", "org", " ", 1, FROM, null, BigDecimal.ZERO, true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(owner))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new CommissionPlan("p", "org", "RIDE", 0, FROM, null, BigDecimal.ZERO, true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(owner))).isInstanceOf(FranchiseException.class).hasMessageContaining("version");
        assertThatThrownBy(() -> new CommissionPlan("p", "org", "RIDE", 1, null, null, BigDecimal.ZERO, true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(owner))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> new CommissionPlan("p", "org", "RIDE", 1, FROM, FROM.minusDays(1), BigDecimal.ZERO, true, RoundingMode.HALF_UP,
                CommissionParty.OWNER, List.of(owner))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> plan(FROM, null, new BigDecimal("-0.01"), RoundingMode.HALF_UP, CommissionParty.OWNER, owner))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("GST");
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, RoundingMode.UNNECESSARY, CommissionParty.OWNER, owner))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> plan(FROM, null, BigDecimal.ZERO, null, CommissionParty.OWNER, owner)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void aReversalIsTheSameEntryWithTheOppositeAmountNamingTheEntryItUndoes() {
        LedgerEntry original = new LedgerEntry("e1", "org", "f1", "evt-1", "RIDE_SUBSCRIPTION", CommissionParty.OWNER, "owner-1",
                new BigDecimal("29.65"), "INR", "p", 3, Instant.parse("2026-10-31T10:00:00Z"), null);

        LedgerEntry reversal = original.reversal("e2", "reversal:evt-1", Instant.parse("2026-11-01T10:00:00Z"));

        assertThat(reversal.amount()).isEqualByComparingTo("-29.65");
        assertThat(reversal.reversesEntryId()).isEqualTo("e1");
        assertThat(reversal.eventId()).isEqualTo("reversal:evt-1");
        assertThat(reversal.party()).isEqualTo(CommissionParty.OWNER);
        assertThat(reversal.partyRef()).isEqualTo("owner-1");
        assertThat(reversal.planVersion()).isEqualTo(3);
        assertThat(reversal.franchiseId()).isEqualTo("f1");
        assertThat(reversal.postedAt()).isEqualTo(Instant.parse("2026-11-01T10:00:00Z"));
    }
}
