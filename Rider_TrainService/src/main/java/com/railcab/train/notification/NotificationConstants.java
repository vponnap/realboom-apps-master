package com.railcab.train.notification;

/** Wire constants of the Rider_NMS notify call made for train events. */
final class NotificationConstants {

    private NotificationConstants() {
    }

    static final String NOTIFY_PATH = "/api/v1/nms/notify";
    static final String API_KEY_HEADER = "X-NMS-API-Key";
    /** Message id is {@code train:<event>:<uuid>}. */
    static final String MESSAGE_ID_PREFIX = "train:";
    static final String MESSAGE_ID_SEPARATOR = ":";
    /** NMS event code is {@code TRAIN_<event>}. */
    static final String EVENT_PREFIX = "TRAIN_";
}
