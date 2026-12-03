package com.rider.rideservice.service;

/** Fixed values of the ops dispute API (docs/RIDE_FLOW_FIXES_2026-11.md section 5) and its lifecycle rows. */
public final class RideDisputeConstants {

    /** Lifecycle event of a dispute resolution (queryable history: never rename). */
    public static final String EVENT_DISPUTE_RESOLVED = "dispute_resolved";
    /** Lifecycle event of an early drop escalated to a dispute (also the state-machine event, see RideStateMachine). */
    public static final String EVENT_EARLY_DROP_ESCALATED = "early_drop_escalated";

    /** Header carrying the acting staff member's user id (set by Rider_AdminAPI from the admin's token). */
    public static final String ACTOR_HEADER = "X-User-Id";

    /** Largest dispute page. */
    public static final int MAX_PAGE_SIZE = 100;
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** {@code status} filter value meaning every ride that has or had a dispute. */
    public static final String STATUS_ALL = "ALL";

    /** Longest resolution note ({@code dispute_note VARCHAR(500)}) and actor id ({@code dispute_resolved_by}). */
    public static final int NOTE_MAX_LENGTH = 500;
    public static final int ACTOR_MAX_LENGTH = 64;

    // ---- lifecycle metadata keys ----
    public static final String META_RESOLUTION = "resolution";
    public static final String META_PREVIOUS_FARE = "previousFare";
    public static final String META_FINAL_FARE = "finalFare";
    public static final String META_NOTE = "note";
    public static final String META_FARE_APPLIED = "fareApplied";
    public static final String META_DISPUTE_REASON = "disputeReason";

    /** Refusal of a cash confirmation while the ride's fare is under review (409). */
    public static final String MSG_CASH_BLOCKED_WHILE_DISPUTED =
            "This trip's fare is under review by support. Collect cash only after support confirms the fare.";

    private RideDisputeConstants() {
    }
}
