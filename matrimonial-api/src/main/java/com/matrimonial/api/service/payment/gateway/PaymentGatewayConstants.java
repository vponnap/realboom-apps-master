package com.matrimonial.api.service.payment.gateway;

/** Fixed values of the Rider_PaymentService integration: paths, request values, idempotency keys and its statuses. */
final class PaymentGatewayConstants {

    // Wire: paths (relative to the payment service base URL).
    static final String PAYMENTS_PATH = "/api/v1/payment/payments";
    static final String RECONCILE_PATH_SUFFIX = "/{id}/reconcile";
    static final String REFUND_PATH_SUFFIX = "/{id}/refund";

    /** Resilient-caller name of the payment service client. */
    static final String PAYMENTS_CALLER = "payments";

    /** Payment method sent when creating a session. */
    static final String METHOD_RAZORPAY = "RAZORPAY";

    // Idempotency keys: <service>:<correlationId> and <service>:refund:<reference>:<amount>.
    static final String KEY_SEPARATOR = ":";
    static final String REFUND_KEY_PART = "refund";

    // Rider_PaymentService payment statuses.
    static final String STATUS_CAPTURED = "CAPTURED";
    static final String STATUS_SETTLED = "SETTLED";
    static final String STATUS_REFUNDED = "REFUNDED";
    static final String STATUS_PARTIALLY_REFUNDED = "PARTIALLY_REFUNDED";
    static final String STATUS_REVERSED = "REVERSED";
    static final String STATUS_FAILED = "FAILED";
    static final String STATUS_CANCELLED = "CANCELLED";
    static final String STATUS_EXPIRED = "EXPIRED";

    // Dev-mode gateway references.
    static final String DEV_REFERENCE_PREFIX = "dev-";
    static final String DEV_REFUND_REFERENCE_PREFIX = "dev-refund-";

    private PaymentGatewayConstants() {
    }
}
