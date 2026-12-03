package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;

/** Organization admins manage the driver subscription plans of their organization and of its franchises. */
public interface DriverSubscriptionPlanUseCase {

    /**
     * A new plan, or a change. On a change {@code franchiseId} and {@code period} are ignored (they never change) and {@code version}
     * is required. {@code cashbackPercent} null: 50%; {@code effectiveFrom} null: today; {@code active} null: on.
     */
    record Command(String franchiseId, String name, SubscriptionPeriod period, BigDecimal price, String currency,
                   BigDecimal cashbackPercent, Boolean active, LocalDate effectiveFrom, LocalDate effectiveTo, Long version) {
    }

    List<DriverSubscriptionPlan> list(String tenantId, String franchiseId, boolean includeInactive);

    DriverSubscriptionPlan create(String tenantId, String actorUserId, Command command);

    DriverSubscriptionPlan update(String tenantId, String actorUserId, String planId, Command command);
}
