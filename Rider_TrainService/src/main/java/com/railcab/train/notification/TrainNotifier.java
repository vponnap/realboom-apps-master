package com.railcab.train.notification;

import java.util.Map;

/**
 * Sends a user-facing message about a train event. Implementations must never throw: a notification
 * failure must not undo a booking, cancellation or refund. The Rider_NMS adapter is the production
 * implementation; {@code LoggingTrainNotifier} is used when {@code railcab.train.nms.enabled=false}.
 */
public interface TrainNotifier {

    /** Events a user can be told about. The NMS template name is {@code TRAIN_<name>}. */
    enum Event {
        BOOKING_CONFIRMED,
        BOOKING_FAILED,
        BOOKING_CANCELLED,
        REFUND_INITIATED,
        REFUND_COMPLETED,
        TDR_FILED
    }

    /**
     * Who to tell. NMS addresses messages by email address or phone number, so the contact details
     * stored on the booking are passed along with the user id.
     *
     * @param userId the UAM user id (may be null for system messages)
     * @param email  contact email, or null
     * @param phone  contact mobile number, or null
     */
    record Recipient(String userId, String email, String phone) {
    }

    /**
     * @param params values for the template placeholders (pnr, trainNumber, amount, ...)
     */
    void notifyUser(Recipient recipient, Event event, Map<String, String> params);
}
