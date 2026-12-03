package com.rider.rideservice.model;

import java.util.List;
import java.util.Set;

/** Shared ride-domain constants (status groupings and cancellation-actor values). */
public final class RideConstants {

    private RideConstants() {
    }

    /**
     * A customer may have at most one ride in any of these statuses. SCHEDULED (a future booking)
     * and the post-trip payment statuses are deliberately excluded. Mirrors the partial unique
     * index {@code uq_ride_requests_active_customer} (migration V4, EARLY_DROP_REQUESTED added in V13).
     */
    public static final List<RideStatus> CUSTOMER_ACTIVE_STATUSES = List.of(
            RideStatus.CREATED, RideStatus.SEARCHING, RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED,
            RideStatus.DRIVER_ARRIVING, RideStatus.DRIVER_AT_PICKUP, RideStatus.RIDE_STARTED,
            RideStatus.EARLY_DROP_REQUESTED);

    /**
     * A driver may be assigned to at most one ride in any of these statuses. Mirrors the partial
     * unique index {@code uq_ride_requests_active_driver} (migration V4, EARLY_DROP_REQUESTED added in V13).
     */
    public static final List<RideStatus> DRIVER_ACTIVE_STATUSES = List.of(
            RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP, RideStatus.RIDE_STARTED, RideStatus.EARLY_DROP_REQUESTED);

    /** Names of the database constraints above, used to translate a lost race into HTTP 409. */
    public static final Set<String> ACTIVE_RIDE_INDEX_NAMES = Set.of(
            "uq_ride_requests_active_customer", "uq_ride_requests_active_driver");

    /** Persisted {@code cancelledBy} values. */
    public static final String CANCELLED_BY_CUSTOMER = "CUSTOMER";
    public static final String CANCELLED_BY_DRIVER = "DRIVER";
    public static final String CANCELLED_BY_SYSTEM = "SYSTEM";

    /** State-machine event names for each cancelling actor. */
    public static final String EVENT_CANCELLED_BY_RIDER = "cancelled_by_rider";
    public static final String EVENT_CANCELLED_BY_DRIVER = "cancelled_by_driver";
    public static final String EVENT_CANCELLED_BY_SYSTEM = "cancelled_by_system";

    /** Payment method value (compared case-insensitively) for rides paid in cash to the driver. */
    public static final String PAYMENT_METHOD_CASH = "Cash";
    /**
     * Payment method value (compared case-insensitively) for rides the rider pays to the driver's own UPI id, by scanning the
     * driver's QR or tapping a {@code upi://pay} link: a direct collection like cash, no payment gateway involved.
     */
    public static final String PAYMENT_METHOD_UPI = "UPI";

    /** Payment-result status and id prefix used when the driver confirms a cash payment. */
    public static final String PAYMENT_RESULT_COMPLETED = "COMPLETED";
    public static final String PAYMENT_RESULT_FAILED = "FAILED";
    public static final String CASH_PAYMENT_ID_PREFIX = "CASH-";

    /** Accepted values of a confirm-cash body's {@code collectedVia} (see {@link CashCollectionChannel}). */
    public static final String COLLECTED_VIA_PATTERN = "^(CASH|UPI)$";
    public static final String COLLECTED_VIA_MESSAGE = "collectedVia must be CASH or UPI.";
    /** Accepted values of a confirm-collection body's {@code channel}. */
    public static final String CHANNEL_MESSAGE = "channel must be CASH or UPI.";
    /** Refusal of a driver confirmation for a ride the rider pays by card or wallet. */
    public static final String MSG_NOT_DIRECT_COLLECTION = "This ride is not paid to the driver directly (cash or UPI).";
    /** Lifecycle metadata key recording how a cash fare was collected. */
    public static final String META_COLLECTED_VIA = "collectedVia";
    /** Lifecycle metadata key of the payment-result status. */
    public static final String META_PAYMENT_STATUS = "paymentStatus";

    /** Payment method value (compared case-insensitively) for rides paid from the rider's credit wallet. */
    public static final String PAYMENT_METHOD_WALLET = "Wallet";
    /** Prefix of the payment id recorded for a ride settled from the wallet. */
    public static final String WALLET_PAYMENT_ID_PREFIX = "WALLET-";

    /** {@code cancelledBy} recorded when an administrator cancels a ride. */
    public static final String CANCELLED_BY_ADMIN = "ADMIN";
    /** Actor role recorded in the lifecycle log for administrator actions. */
    public static final String ADMIN_ACTOR_ROLE = "ADMIN";

}
