package com.rider.rideservice.client;

/** Wire constants for calls to Rider_PaymentService's internal API. */
public final class PaymentClientConstants {

    /** Records a direct collection (cash or UPI paid to the driver); relative to the payment base URL. Idempotent on the ride id. */
    public static final String DIRECT_COLLECTIONS_PATH = "/api/v1/internal/payments/direct-collections";

    /** The organization the call acts for (the ride's), required by the payment service's internal API. */
    public static final String TENANT_HEADER = "X-Tenant-Id";

    /** Name of the downstream in the resilience metrics and in {@code DownstreamUnavailableException}. */
    public static final String PAYMENT_DOWNSTREAM = "payment-service";

    private PaymentClientConstants() {
    }
}
