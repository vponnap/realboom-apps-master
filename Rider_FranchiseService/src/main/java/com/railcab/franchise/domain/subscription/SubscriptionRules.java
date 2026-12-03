package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The rules of driver subscriptions, as pure functions: event ids, calendar, which plans a driver gets, cashback, dues. */
public final class SubscriptionRules {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    /** The newest plan first: the latest start, then the id (so the choice is stable). */
    private static final Comparator<DriverSubscriptionPlan> NEWEST_FIRST = Comparator
            .comparing(DriverSubscriptionPlan::effectiveFrom).reversed().thenComparing(DriverSubscriptionPlan::id);

    private SubscriptionRules() {
    }

    /** @return the event id of the charge of the period starting on {@code periodStart} */
    public static String chargeEventId(String subscriptionId, LocalDate periodStart) {
        return DriverSubscriptionConstants.CHARGE_EVENT_PREFIX + subscriptionId + DriverSubscriptionConstants.EVENT_SEPARATOR + periodStart;
    }

    /** @return the event id of the cashback of that charge */
    public static String cashbackEventId(String subscriptionId, LocalDate periodStart) {
        return DriverSubscriptionConstants.CASHBACK_EVENT_PREFIX + subscriptionId + DriverSubscriptionConstants.EVENT_SEPARATOR + periodStart;
    }

    /** @return today in the subscription calendar (Asia/Kolkata) */
    public static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), DriverSubscriptionConstants.ZONE);
    }

    /** @return the moment a period ending on {@code end} stops covering the driver (the start of that day) */
    public static Instant validUntil(LocalDate end) {
        return end == null ? null : end.atStartOfDay(DriverSubscriptionConstants.ZONE).toInstant();
    }

    /** @return the cashback of {@code price} at {@code percent}, to the paisa, rounded half up */
    public static BigDecimal cashback(BigDecimal price, BigDecimal percent) {
        if (percent == null || percent.signum() <= 0) {
            return BigDecimal.ZERO.setScale(DriverSubscriptionConstants.MONEY_SCALE);
        }
        return price.multiply(percent).divide(HUNDRED, DriverSubscriptionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** @return the dues a driver would have after paying {@code price}: their earnings pay first, the rest is added to the dues */
    public static BigDecimal duesAfter(BigDecimal earnings, BigDecimal dues, BigDecimal price) {
        BigDecimal uncovered = price.subtract(earnings.max(BigDecimal.ZERO)).max(BigDecimal.ZERO);
        return dues.max(BigDecimal.ZERO).add(uncovered);
    }

    /**
     * The plans open to a driver, one per period: their franchise's plan where it has one, otherwise the organization's. Plans of
     * other franchises are never offered. Of several plans of the same scope and period the newest wins.
     *
     * @param inForce     the organization's plans in force today
     * @param franchiseId the driver's franchise, or null for a company-run driver
     */
    public static List<DriverSubscriptionPlan> plansFor(Collection<DriverSubscriptionPlan> inForce, String franchiseId) {
        Map<SubscriptionPeriod, DriverSubscriptionPlan> chosen = new EnumMap<>(SubscriptionPeriod.class);
        inForce.stream().filter(DriverSubscriptionPlan::organizationWide).sorted(NEWEST_FIRST)
                .forEach(p -> chosen.putIfAbsent(p.period(), p));
        if (franchiseId != null) {
            Map<SubscriptionPeriod, DriverSubscriptionPlan> own = new EnumMap<>(SubscriptionPeriod.class);
            inForce.stream().filter(p -> franchiseId.equals(p.franchiseId())).sorted(NEWEST_FIRST)
                    .forEach(p -> own.putIfAbsent(p.period(), p));
            chosen.putAll(own);
        }
        return List.copyOf(chosen.values());
    }

    /** @return the plan with this id among those open to the driver */
    public static Optional<DriverSubscriptionPlan> openPlan(Collection<DriverSubscriptionPlan> inForce, String franchiseId, String planId) {
        return plansFor(inForce, franchiseId).stream().filter(p -> p.id().equals(planId)).findFirst();
    }

    /**
     * Whether the subscription lets the driver work at {@code now}: ACTIVE and inside its paid period, or just past its end while
     * an auto-renewal is due ({@code grace}, so a driver is not stopped in the minutes before the renewal job runs).
     */
    public static boolean active(DriverSubscription subscription, Instant now, Duration grace) {
        if (subscription == null || subscription.status() != SubscriptionStatus.ACTIVE || subscription.currentPeriodEnd() == null) {
            return false;
        }
        Instant until = validUntil(subscription.currentPeriodEnd());
        return now.isBefore(until) || (subscription.autoRenew() && now.isBefore(until.plus(grace)));
    }

    /**
     * The first day of the next period to charge: the end of the paid one, or today when that is already past (a renewal that comes
     * late never charges for days gone by), or today for a subscription never paid.
     */
    public static LocalDate nextPeriodStart(DriverSubscription subscription, LocalDate today) {
        LocalDate end = subscription == null ? null : subscription.currentPeriodEnd();
        return end == null || end.isBefore(today) ? today : end;
    }

    /** @return why a driver has no active subscription, or null when it is active */
    public static BlockedReason reason(DriverSubscription subscription, boolean active) {
        if (active) {
            return null;
        }
        if (subscription == null) {
            return BlockedReason.NO_SUBSCRIPTION;
        }
        return subscription.blockedReason() != null ? subscription.blockedReason() : BlockedReason.EXPIRED;
    }
}
