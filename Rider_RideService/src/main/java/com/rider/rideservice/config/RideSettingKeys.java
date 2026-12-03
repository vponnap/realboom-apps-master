package com.rider.rideservice.config;

/**
 * Keys of the ride settings in Rider_ConfigService's catalogue ({@code config-definitions.json}).
 * The names are queryable history there; never rename them.
 */
public final class RideSettingKeys {

    /**
     * Seconds a SEARCHING ride waits for a driver to accept before it ends as NO_DRIVER (per city). Replaces the retired
     * {@code dispatch.noDriverTimeoutMinutes}. The catalogue allows 180 to 300; values outside are clamped to that range.
     */
    public static final String SEARCH_NO_DRIVER_TIMEOUT_SECONDS = "ride.search.noDriverTimeoutSeconds";
    public static final int SEARCH_NO_DRIVER_TIMEOUT_SECONDS_DEFAULT = 240;
    public static final int SEARCH_NO_DRIVER_TIMEOUT_SECONDS_MIN = 180;
    public static final int SEARCH_NO_DRIVER_TIMEOUT_SECONDS_MAX = 300;
    public static final String DRIVER_ARRIVING_FEE = "ride.cancellation.driverArrivingFee";
    public static final String SOS_ESCALATION_THRESHOLD_MINUTES = "ride.sos.escalationThresholdMinutes";
    public static final String SOS_ESCALATION_NOTIFY_USER_IDS = "ride.sos.escalationNotifyUserIds";
    public static final String SOS_NOTIFY_CONTACTS_ON_CREATE = "ride.sos.notifyContactsOnCreate";
    public static final String SCHEDULED_REMINDER_LEAD_MINUTES = "ride.scheduledRide.reminderLeadMinutes";
    public static final String SCHEDULED_MAX_ADVANCE_DAYS = "ride.scheduledRide.maxAdvanceDays";
    public static final String START_OTP_MAX_ATTEMPTS = "ride.startOtp.maxAttempts";
    public static final String START_OTP_LOCKOUT_MINUTES = "ride.startOtp.lockoutMinutes";
    /** Refuse bookings outside a LIVE city (and the other location refusals); catalogue default false. */
    public static final String SERVICEABILITY_ENFORCE = "ride.serviceability.enforce";
    public static final boolean SERVICEABILITY_ENFORCE_DEFAULT = false;
    /** ALLOW, ALLOW_WITH_FEE or BLOCK a drop point outside the pickup city; catalogue default ALLOW. */
    public static final String DROP_OUTSIDE_AREA = "ride.dropOutsideArea";

    // ---- arrival / completion location checks (catalogue defaults used when live config is off) ----
    public static final String ARRIVAL_RADIUS_METERS = "ride.arrival.radiusMeters";
    public static final int ARRIVAL_RADIUS_METERS_DEFAULT = 500;
    public static final String COMPLETION_RADIUS_METERS = "ride.completion.radiusMeters";
    public static final int COMPLETION_RADIUS_METERS_DEFAULT = 500;
    public static final String LOCATION_CHECK_ENFORCE = "ride.locationCheck.enforce";
    /** Default on since docs/RIDE_FLOW_FIXES_2026-11.md (B6): completing away from the drop needs an early drop. */
    public static final boolean LOCATION_CHECK_ENFORCE_DEFAULT = true;
    public static final String LOCATION_MAX_AGE_SECONDS = "ride.location.maxAgeSeconds";
    public static final int LOCATION_MAX_AGE_SECONDS_DEFAULT = 60;
    public static final String LOCATION_OVERRIDE_ALLOWED = "ride.locationOverride.allowed";
    public static final boolean LOCATION_OVERRIDE_ALLOWED_DEFAULT = true;

    // ---- early drop ----
    public static final String EARLY_DROP_CONFIRM_TIMEOUT_SECONDS = "ride.earlyDrop.confirmTimeoutSeconds";
    public static final int EARLY_DROP_CONFIRM_TIMEOUT_SECONDS_DEFAULT = 180;
    /** ACCEPT, REJECT or ESCALATE (the default, see {@code EarlyDropTimeoutAction.DEFAULT}). */
    public static final String EARLY_DROP_TIMEOUT_ACTION = "ride.earlyDrop.timeoutAction";
    /** Seconds after an unanswered early-drop request when the confirmation call is placed; 0 = no call. */
    public static final String EARLY_DROP_VOICE_CALL_AFTER_SECONDS = "ride.earlyDrop.voiceCallAfterSeconds";
    public static final int EARLY_DROP_VOICE_CALL_AFTER_SECONDS_DEFAULT = 45;

    // ---- driver nearby and waiting charge ----
    /** How close to pickup the driver must come before the one DRIVER_NEARBY push. */
    public static final String DRIVER_NEARBY_RADIUS_METERS = "ride.driverNearby.radiusMeters";
    public static final int DRIVER_NEARBY_RADIUS_METERS_DEFAULT = 1000;
    /** Free waiting minutes after the driver arrives at pickup. */
    public static final String WAITING_FREE_MINUTES = "ride.waiting.freeMinutes";
    public static final int WAITING_FREE_MINUTES_DEFAULT = 3;

    // ---- live trip sharing ----
    /**
     * Base address of the public tracking page; empty (the default) falls back to the deployment value
     * {@link #SHARE_DEFAULT_BASE_URL_PROPERTY}. An admin value always wins.
     */
    public static final String SHARE_BASE_URL = "ride.share.baseUrl";
    public static final String SHARE_BASE_URL_DEFAULT = "";
    public static final String SHARE_MAX_HOURS = "ride.share.maxHours";
    public static final int SHARE_MAX_HOURS_DEFAULT = 6;
    public static final String SHARE_ENDED_GRACE_MINUTES = "ride.share.endedGraceMinutes";
    public static final int SHARE_ENDED_GRACE_MINUTES_DEFAULT = 10;
    /** Prefix of the deployment-level sharing properties ({@link ShareLinkProperties}). */
    public static final String SHARE_PROPERTIES_PREFIX = "rider.share";
    /** Property (env RIDE_SHARE_BASE_URL) used when {@link #SHARE_BASE_URL} is blank. */
    public static final String SHARE_DEFAULT_BASE_URL_PROPERTY = "rider.share.default-base-url";
    /** The only scheme a tracking-page origin may use. */
    public static final String SHARE_BASE_URL_SCHEME = "https";

    private RideSettingKeys() {
    }
}
