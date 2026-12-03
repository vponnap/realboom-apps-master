package com.railcab.franchise.domain.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The pure rules of driver subscriptions: ids, calendar, plan choice, cashback, dues and activity. */
class SubscriptionRulesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 10, 31);

    private static DriverSubscriptionPlan plan(String id, String franchise, SubscriptionPeriod period, LocalDate from) {
        return new DriverSubscriptionPlan(id, "org-a", franchise, id, period, new BigDecimal("100"), "INR", new BigDecimal("50"), true, from,
                null, 0);
    }

    private static DriverSubscription subscription(SubscriptionStatus status, boolean autoRenew, LocalDate end, BlockedReason reason) {
        return new DriverSubscription("s1", "org-a", "d1", null, "p1", null, status, autoRenew, end == null ? null : end.minusDays(1), end,
                reason, null, 0, Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void eventIdsNameTheSubscriptionAndThePeriodStart() {
        assertThat(SubscriptionRules.chargeEventId("s1", DAY)).isEqualTo("driver-subscription:s1:2026-10-31");
        assertThat(SubscriptionRules.cashbackEventId("s1", DAY)).isEqualTo("driver-subscription-cashback:s1:2026-10-31");
    }

    @Test
    void theCalendarIsKolkatas() {
        assertThat(SubscriptionRules.today(Clock.fixed(Instant.parse("2026-10-31T18:29:59Z"), ZoneOffset.UTC))).isEqualTo(DAY);
        assertThat(SubscriptionRules.today(Clock.fixed(Instant.parse("2026-10-31T18:30:00Z"), ZoneOffset.UTC))).isEqualTo(DAY.plusDays(1));
        assertThat(SubscriptionRules.validUntil(DAY)).isEqualTo(Instant.parse("2026-10-30T18:30:00Z"));
        assertThat(SubscriptionRules.validUntil(null)).isNull();
    }

    @Test
    void periodsEndADayAWeekOrAMonthLater() {
        assertThat(SubscriptionPeriod.DAILY.endOf(DAY)).isEqualTo(DAY.plusDays(1));
        assertThat(SubscriptionPeriod.WEEKLY.endOf(DAY)).isEqualTo(DAY.plusDays(7));
        assertThat(SubscriptionPeriod.MONTHLY.endOf(DAY)).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void cashbackIsAPercentOfThePriceToThePaisa() {
        assertThat(SubscriptionRules.cashback(new BigDecimal("100"), new BigDecimal("50"))).isEqualByComparingTo("50.00");
        assertThat(SubscriptionRules.cashback(new BigDecimal("99.99"), new BigDecimal("33.33"))).isEqualByComparingTo("33.33");
        assertThat(SubscriptionRules.cashback(new BigDecimal("100"), BigDecimal.ZERO)).isEqualByComparingTo("0");
        assertThat(SubscriptionRules.cashback(new BigDecimal("100"), null)).isEqualByComparingTo("0");
    }

    @Test
    void earningsPayFirstAndTheRestIsAddedToTheDues() {
        assertThat(SubscriptionRules.duesAfter(new BigDecimal("150"), BigDecimal.ZERO, new BigDecimal("100"))).isEqualByComparingTo("0");
        assertThat(SubscriptionRules.duesAfter(new BigDecimal("40"), new BigDecimal("10"), new BigDecimal("100"))).isEqualByComparingTo("70");
        assertThat(SubscriptionRules.duesAfter(new BigDecimal("-5"), new BigDecimal("-1"), new BigDecimal("100"))).isEqualByComparingTo("100");
    }

    @Test
    void aFranchisePlanReplacesTheOrganizationsOfTheSamePeriodAndTheNewestWins() {
        DriverSubscriptionPlan orgDaily = plan("org-daily", null, SubscriptionPeriod.DAILY, DAY);
        DriverSubscriptionPlan olderOrgWeekly = plan("org-weekly-old", null, SubscriptionPeriod.WEEKLY, DAY.minusDays(10));
        DriverSubscriptionPlan orgWeekly = plan("org-weekly", null, SubscriptionPeriod.WEEKLY, DAY.minusDays(1));
        DriverSubscriptionPlan frWeekly = plan("fr-weekly", "fr-1", SubscriptionPeriod.WEEKLY, DAY.minusDays(30));
        DriverSubscriptionPlan otherFr = plan("fr2-monthly", "fr-2", SubscriptionPeriod.MONTHLY, DAY);
        List<DriverSubscriptionPlan> all = List.of(orgDaily, olderOrgWeekly, orgWeekly, frWeekly, otherFr);

        assertThat(SubscriptionRules.plansFor(all, "fr-1")).extracting(DriverSubscriptionPlan::id).containsExactly("org-daily", "fr-weekly");
        assertThat(SubscriptionRules.plansFor(all, null)).extracting(DriverSubscriptionPlan::id).containsExactly("org-daily", "org-weekly");
        assertThat(SubscriptionRules.openPlan(all, "fr-1", "org-weekly")).isEmpty();
        assertThat(SubscriptionRules.openPlan(all, null, "org-weekly")).contains(orgWeekly);
    }

    @Test
    void aPlanIsInForceWhileActiveAndBetweenItsDates() {
        DriverSubscriptionPlan p = new DriverSubscriptionPlan("p", "o", null, "n", SubscriptionPeriod.DAILY, BigDecimal.TEN, "INR",
                BigDecimal.ONE, true, DAY, DAY.plusDays(2), 0);
        assertThat(p.inForceOn(DAY.minusDays(1))).isFalse();
        assertThat(p.inForceOn(DAY.plusDays(2))).isTrue();
        assertThat(p.inForceOn(DAY.plusDays(3))).isFalse();
        assertThat(p.organizationWide()).isTrue();
    }

    @Test
    void aSubscriptionIsActiveInsideItsPeriodOrInTheGraceOfAnAutoRenewal() {
        Duration grace = Duration.ofHours(2);
        Instant end = SubscriptionRules.validUntil(DAY);
        assertThat(SubscriptionRules.active(subscription(SubscriptionStatus.ACTIVE, false, DAY, null), end.minusSeconds(1), grace)).isTrue();
        assertThat(SubscriptionRules.active(subscription(SubscriptionStatus.ACTIVE, false, DAY, null), end, grace)).isFalse();
        assertThat(SubscriptionRules.active(subscription(SubscriptionStatus.ACTIVE, true, DAY, null), end.plusSeconds(3600), grace)).isTrue();
        assertThat(SubscriptionRules.active(subscription(SubscriptionStatus.BLOCKED_DUES, true, DAY, null), end.minusSeconds(1), grace)).isFalse();
        assertThat(SubscriptionRules.active(subscription(SubscriptionStatus.EXPIRED, true, null, null), end, grace)).isFalse();
        assertThat(SubscriptionRules.active(null, end, grace)).isFalse();
    }

    @Test
    void theNextPeriodStartsWhereThePaidOneEndsButNeverInThePast() {
        assertThat(SubscriptionRules.nextPeriodStart(subscription(SubscriptionStatus.ACTIVE, true, DAY, null), DAY)).isEqualTo(DAY);
        assertThat(SubscriptionRules.nextPeriodStart(subscription(SubscriptionStatus.ACTIVE, true, DAY, null), DAY.plusDays(3)))
                .isEqualTo(DAY.plusDays(3));
        assertThat(SubscriptionRules.nextPeriodStart(subscription(SubscriptionStatus.ACTIVE, true, DAY.plusDays(5), null), DAY))
                .isEqualTo(DAY.plusDays(5));
        assertThat(SubscriptionRules.nextPeriodStart(null, DAY)).isEqualTo(DAY);
    }

    @Test
    void theReasonSaysWhyADriverIsNotActive() {
        assertThat(SubscriptionRules.reason(null, true)).isNull();
        assertThat(SubscriptionRules.reason(null, false)).isEqualTo(BlockedReason.NO_SUBSCRIPTION);
        assertThat(SubscriptionRules.reason(subscription(SubscriptionStatus.BLOCKED_DUES, true, DAY, BlockedReason.DUES_LIMIT), false))
                .isEqualTo(BlockedReason.DUES_LIMIT);
        assertThat(SubscriptionRules.reason(subscription(SubscriptionStatus.ACTIVE, false, DAY, null), false)).isEqualTo(BlockedReason.EXPIRED);
    }

    @Test
    void theDuesLimitIsTheOrganizationsOwnOrTheDefault() {
        DriverSubscriptionSettings settings = new DriverSubscriptionSettings(new BigDecimal("300"), Map.of("org-b", new BigDecimal("500")),
                Duration.ZERO, Duration.ZERO, 1, Duration.ZERO, true);
        assertThat(settings.duesLimit("org-a")).isEqualByComparingTo("300");
        assertThat(settings.duesLimit("org-b")).isEqualByComparingTo("500");
        assertThat(new DriverSubscriptionSettings(BigDecimal.ONE, null, Duration.ZERO, Duration.ZERO, 1, Duration.ZERO, true)
                .duesLimitByTenant()).isEmpty();
    }

    @Test
    void aSubscriptionKnowsItsRenewalPlanAndItsCopies() {
        DriverSubscription s = subscription(SubscriptionStatus.ACTIVE, true, DAY, null);
        Instant at = Instant.parse("2026-11-01T00:00:00Z");
        assertThat(s.renewalPlanId()).isEqualTo("p1");
        assertThat(s.switchingTo("p1", at).nextPlanId()).isNull();
        assertThat(s.switchingTo("p2", at).renewalPlanId()).isEqualTo("p2");
        assertThat(s.withAutoRenew(false, at).autoRenew()).isFalse();
        assertThat(s.reminded(DAY, at).reminderSentFor()).isEqualTo(DAY);
        assertThat(s.stopped(SubscriptionStatus.BLOCKED_DUES, BlockedReason.DUES_LIMIT, at).blockedReason()).isEqualTo(BlockedReason.DUES_LIMIT);
        DriverSubscription paid = s.switchingTo("p2", at).paid("p2", "fr-1", DAY, DAY.plusDays(1), at);
        assertThat(paid.planId()).isEqualTo("p2");
        assertThat(paid.nextPlanId()).isNull();
        assertThat(paid.franchiseId()).isEqualTo("fr-1");
        assertThat(paid.updatedAt()).isEqualTo(at);
    }
}
