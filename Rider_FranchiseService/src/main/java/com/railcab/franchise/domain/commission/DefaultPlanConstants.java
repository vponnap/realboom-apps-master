package com.railcab.franchise.domain.commission;

/**
 * The default commission plans of a franchise-model ride organization (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D8 and D9), created
 * on request by "apply default plans": per franchise of the ride app, a ride plan (RIDE_COMPLETED) giving the driver everything and a
 * driver subscription plan (DRIVER_SUBSCRIPTION) shared between the franchise owner and the platform; and, for company-run drivers and
 * drivers not linked to a franchise, an organization-level ride plan of the ride app giving the driver everything and a subscription plan
 * giving the platform everything.
 */
public final class DefaultPlanConstants {

    /** The ride app (UAM application code) the default plans are for. */
    public static final String RIDE_APPLICATION = "BESTRIDE_RIDER_APP";

    /** The event a finished ride is booked as. */
    public static final String RIDE_EVENT = "RIDE_COMPLETED";

    /** The event a driver subscription charge is booked as. */
    public static final String SUBSCRIPTION_EVENT = "DRIVER_SUBSCRIPTION";

    /** The driver's (PROVIDER) share of a ride under the default ride plans (organization and franchise): 100%. */
    public static final int RIDE_PROVIDER_BP = 10_000;

    /** The franchise owner's share of a driver subscription under a franchise's default plan: 50% (the platform has the rest). */
    public static final int SUBSCRIPTION_OWNER_BP = 5_000;

    private DefaultPlanConstants() {
    }
}
