package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Money;

/**
 * Tells a float holder through the notification service. Best effort: an implementation never throws, and a failure to
 * notify never fails or delays a posting.
 */
public interface FloatNotifier {

    /**
     * What a notification is about. {@code messageKey} makes the notification idempotent (a retry or replay of the same
     * posting is dropped by the notification service).
     */
    record FloatNotice(String tenantId, String userId, String accountId, String eventCode, Money balance, Money threshold,
                       Money creditLimit, Money attemptedAmount, String messageKey, String correlationId) {
    }

    /** Sends the notice to the float holder. */
    void notifyHolder(FloatNotice notice);
}
