package com.rider.rideservice.service;

import java.util.List;

/**
 * Fixed NMS values sent with ride-lifecycle notifications: the origin (so each message is traceable in the communication
 * log), the event names of docs/RIDE_FLOW_FIXES_2026-11.md section 3 (NMS event = push {@code type} = STOMP frame
 * {@code event}; part of the app contract, never rename them), the variable names and the channel lists.
 */
public final class RideNotificationConstants {

    /** NMS origin: the service asking for the notification. */
    public static final String NMS_SOURCE_SERVICE = "rider-ride";

    /** NMS origin: entity type ride-lifecycle notifications are about (entity id is the ride id). */
    public static final String NMS_ENTITY_TYPE_RIDE = "RIDE";

    /** NMS event code of the reminder sent before a scheduled ride. */
    public static final String SCHEDULED_RIDE_REMINDER_EVENT = "SCHEDULED_RIDE_REMINDER";

    // ---- events ----
    public static final String EVENT_DRIVER_NEARBY = "DRIVER_NEARBY";
    public static final String EVENT_DRIVER_ARRIVED = "DRIVER_ARRIVED";
    public static final String EVENT_WAITING_CHARGE_STARTED = "WAITING_CHARGE_STARTED";
    public static final String EVENT_RIDE_STARTED = "RIDE_STARTED";
    public static final String EVENT_PAYMENT_PENDING = "PAYMENT_PENDING";
    public static final String EVENT_PAYMENT_COMPLETED = "PAYMENT_COMPLETED";
    public static final String EVENT_RIDE_CLOSED = "RIDE_CLOSED";
    public static final String EVENT_EARLY_DROP_CONFIRM_CALL = "EARLY_DROP_CONFIRM_CALL";
    public static final String EVENT_RIDE_DISPUTE_OPENED = "RIDE_DISPUTE_OPENED";
    public static final String EVENT_RIDE_DISPUTE_RESOLVED = "RIDE_DISPUTE_RESOLVED";
    /** STOMP frame on /topic/rides/{id} when the search timed out (the customer app's existing name). */
    public static final String FRAME_NO_DRIVER = "NO_DRIVER";
    /** NMS event (= push type the customer app maps) when the search timed out. */
    public static final String EVENT_NO_DRIVER_FOUND = "NO_DRIVER_FOUND";

    // ---- template variables (all strings) ----
    public static final String VAR_RIDE_ID = "rideId";
    public static final String VAR_DISTANCE_METERS = "distanceMeters";
    public static final String VAR_DRIVER_NAME = "driverName";
    public static final String VAR_VEHICLE_NUMBER = "vehicleNumber";
    public static final String VAR_ARRIVED_AT_PICKUP_AT = "arrivedAtPickupAt";
    public static final String VAR_FREE_WAITING_MINUTES = "freeWaitingMinutes";
    public static final String VAR_WAITING_CHARGE_PER_MIN = "waitingChargePerMin";
    public static final String VAR_WAITING_MINUTES = "waitingMinutes";
    public static final String VAR_WAITING_CHARGE = "waitingCharge";
    public static final String VAR_FINAL_FARE = "finalFare";
    public static final String VAR_PAYMENT_METHOD = "paymentMethod";
    /** PAYMENT_COMPLETED of a cash ride: how the driver collected it (CASH or UPI). */
    public static final String VAR_COLLECTED_VIA = "collectedVia";
    public static final String VAR_EARLY_DROP_EXPIRES_AT = "earlyDropExpiresAt";
    public static final String VAR_DROP_ADDRESS = "dropAddress";
    public static final String VAR_REASON = "reason";
    public static final String VAR_RESOLUTION = "resolution";
    /** NO_DRIVER_FOUND: how long the search ran before it gave up, in seconds. */
    public static final String VAR_SEARCH_TIMEOUT_SECONDS = "searchTimeoutSeconds";

    // ---- channels (NMS NotificationChannel names) ----
    public static final String CHANNEL_FCM_PUSH = "FCM_PUSH";
    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final String CHANNEL_SMS = "SMS";
    public static final String CHANNEL_VOICE = "VOICE";

    /** Push plus the in-app inbox: every new ride event of the contract. */
    public static final List<String> CHANNELS_PUSH_IN_APP = List.of(CHANNEL_FCM_PUSH, CHANNEL_IN_APP);
    /** The early-drop request: push, in-app and an SMS to the customer's phone. */
    public static final List<String> CHANNELS_PUSH_IN_APP_SMS = List.of(CHANNEL_FCM_PUSH, CHANNEL_IN_APP, CHANNEL_SMS);
    /** The automated confirmation call. */
    public static final List<String> CHANNELS_VOICE = List.of(CHANNEL_VOICE);

    private RideNotificationConstants() {
    }
}
