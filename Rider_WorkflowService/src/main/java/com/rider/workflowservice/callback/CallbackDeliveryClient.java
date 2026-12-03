package com.rider.workflowservice.callback;

/** Sends one saved callback to its owner. Implementations never throw: a failure is a {@link DeliveryResult}. */
public interface CallbackDeliveryClient {

    /** Whether the owner accepted it (any 2xx), and if not, a short reason that is safe to store and show. */
    record DeliveryResult(boolean delivered, String detail) {
        public static DeliveryResult ok() {
            return new DeliveryResult(true, null);
        }

        public static DeliveryResult failed(String detail) {
            return new DeliveryResult(false, detail);
        }
    }

    DeliveryResult deliver(String callbackUrl, String idempotencyKey, String payloadJson, String correlationId);
}
