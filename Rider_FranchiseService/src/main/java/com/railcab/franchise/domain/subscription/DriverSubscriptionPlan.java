package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What drivers pay per period. {@code franchiseId} null: the organization's plan; otherwise one franchise's, which replaces the
 * organization's plan of the same period for that franchise's drivers. The price is charged from the driver's earnings at the start
 * of each period and {@code cashbackPercent} of it is given back the next day by the platform.
 */
public record DriverSubscriptionPlan(String id, String tenantId, String franchiseId, String name, SubscriptionPeriod period,
                                     BigDecimal price, String currency, BigDecimal cashbackPercent, boolean active,
                                     LocalDate effectiveFrom, LocalDate effectiveTo, long version) {

    /** @return true when the plan is switched on and in force on {@code day} */
    public boolean inForceOn(LocalDate day) {
        return active && !effectiveFrom.isAfter(day) && (effectiveTo == null || !effectiveTo.isBefore(day));
    }

    /** @return true for an organization-wide plan (no franchise) */
    public boolean organizationWide() {
        return franchiseId == null;
    }
}
