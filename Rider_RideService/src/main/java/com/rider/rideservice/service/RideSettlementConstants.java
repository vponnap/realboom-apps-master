package com.rider.rideservice.service;

import com.rider.rideservice.model.RideStatus;
import java.util.Set;

/**
 * Fixed values of settling a ride. There is deliberately no fee percentage here: a ride's commission is decided only by the
 * central commission plan (Rider_FranchiseService), never by this app (docs/FRANCHISE_PLAN.md, step 10).
 */
public final class RideSettlementConstants {

    /** Scale of the fare and its parts. */
    public static final int MONEY_SCALE = 2;
    /** Why a ride's fare split waits: its organization has no commission plan in force (the ride retries later). */
    public static final String NO_PLAN_MESSAGE = "No commission plan in force for ride ";
    /** Why a ride is never split nor settled: it has no organization, so no commission plan can apply to it. */
    public static final String NO_ORGANIZATION_MESSAGE = "No organization, so no commission plan, for ride ";
    /** Stable marker of the ERROR log for a ride refused for having no organization: monitoring alerts on this text. */
    public static final String ALERT_RIDE_WITHOUT_ORGANIZATION = "ALERT ride-without-organization";
    /** Why a ride's fare split is refused: the plan gives the driver a negative share or more than the fare. */
    public static final String IMPOSSIBLE_SHARE_MESSAGE = "The commission plan gives an impossible driver share for ride ";

    public static final String REFERENCE_TYPE_RIDE = "RIDE";
    public static final String IDEMPOTENCY_KEY_PREFIX = "ride-settlement:";
    public static final String DESCRIPTION_PREFIX = "Ride ";

    /** Wallet answers that will not change on a retry: the ride is marked as failed. Any other answer is retried. */
    public static final Set<String> FINAL_WALLET_ERRORS =
            Set.of("INSUFFICIENT_BALANCE", "ACCOUNT_FROZEN", "VALIDATION_ERROR", "LIMIT_EXCEEDED");

    /** A ride whose fare split may be fixed: the trip is over (same statuses as the background fill and its index, V16). */
    public static final Set<RideStatus> FINISHED_STATUSES =
            Set.of(RideStatus.PAYMENT_PENDING, RideStatus.PAYMENT_COMPLETED, RideStatus.CLOSED);

    /** Event type of a finished ride's sale in the commission ledger. */
    public static final String SALE_EVENT_TYPE = "RIDE_COMPLETED";

    private RideSettlementConstants() {
    }
}
