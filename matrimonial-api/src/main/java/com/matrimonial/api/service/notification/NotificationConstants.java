package com.matrimonial.api.service.notification;

import java.util.List;

/** Fixed values of the Rider_NMS integration: path, event codes, channel codes and the activation message texts. */
public final class NotificationConstants {

    public static final String NOTIFY_PATH = "/api/v1/nms/notify";
    /** Resilient-caller name of the NMS client. */
    public static final String NMS_CALLER = "nms";
    /** Notifications are best effort and not idempotent at NMS, so they get exactly one attempt. */
    public static final int NMS_MAX_ATTEMPTS = 1;
    /** Entity type recorded as the origin of a message sent to one user. */
    public static final String ENTITY_TYPE_USER = "USER";

    // NMS event codes (each has a template at NMS).
    public static final String EVENT_NOTIFICATION = "MATRIMONY_NOTIFICATION";
    public static final String EVENT_ACCOUNT_ACTIVATED = "MATRIMONY_ACCOUNT_ACTIVATED";

    // NMS channel codes.
    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final String CHANNEL_PUSH = "FCM_PUSH";
    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";
    /** Channels of a notification sent to the user's id only. */
    public static final List<String> DEFAULT_CHANNELS = List.of(CHANNEL_IN_APP, CHANNEL_PUSH);

    // Sign-in details of the account activation message (filled into the NMS template).
    public static final String ACTIVATION_WITH_PASSWORD = "Sign in with your email %s and this temporary password: %s. You will be asked to choose a new password after you sign in.";
    public static final String ACTIVATION_WITHOUT_PASSWORD = "Sign in with a one-time code sent to your email or mobile number, or use \"Forgot password\" if you already have a password.";

    private NotificationConstants() {
    }
}
