package com.railcab.franchise.application;

import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.rule.RuleScope;

/**
 * "Apply default plans" for a franchise-model ride organization (D8, D9). Nothing is created for any organization until an administrator
 * asks; asking again creates only what is still missing, so it is safe to repeat (for example after new franchises were opened). A plan
 * an administrator already set is never replaced: the created plans are ordinary plans, edited or closed like any other.
 */
public interface DefaultCommissionPlansUseCase {

    /**
     * What to create. Every field is optional: {@code effectiveFrom} defaults to today, {@code rideProviderBp} (the driver's share of a
     * ride, the platform has the rest) to 10000, {@code subscriptionOwnerBp} (the franchise owner's share of a driver subscription, the
     * platform has the rest) to 5000.
     */
    record Command(LocalDate effectiveFrom, Integer rideProviderBp, Integer subscriptionOwnerBp) {
    }

    /** CREATED: the plan was added now; EXISTING: the scope already had a plan, which was left as it is. */
    enum Outcome {
        CREATED, EXISTING
    }

    /** One default plan: its scope, what happened and the plan's id (null when an existing plan was kept). */
    record Result(RuleScope scope, Outcome outcome, String planId) {
    }

    /**
     * Creates the default plans the organization does not have yet: for company-run drivers, the ride app's DRIVER_SUBSCRIPTION plan
     * (platform 100%); for every active franchise that takes the ride app, a RIDE_COMPLETED plan (driver {@code rideProviderBp}, unless
     * the franchise already has its own ride plan for every event) and a DRIVER_SUBSCRIPTION plan (owner {@code subscriptionOwnerBp}).
     *
     * @throws com.railcab.franchise.domain.FranchiseException (INVALID) for a share outside 0 to 10000 basis points
     */
    List<Result> apply(String tenantId, String actorUserId, Command command);
}
