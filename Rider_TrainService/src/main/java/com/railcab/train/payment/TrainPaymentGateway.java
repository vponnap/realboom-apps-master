package com.railcab.train.payment;

import java.math.BigDecimal;
import java.util.Map;

/**
 * The payment provider as the train features see it. Razorpay is the only implementation today
 * ({@code RazorpayTrainPaymentGateway}); callers depend on this port, never on the vendor SDK.
 *
 * <p>Amounts are in rupees as {@link BigDecimal} with two decimals. Conversion to the provider's
 * minor unit happens inside the adapter only.
 */
public interface TrainPaymentGateway {

    /** Public key id the client needs to open checkout. */
    String publicKeyId();

    /**
     * Creates a provider order for a booking.
     *
     * @param receipt  our own unique reference (use the booking's client transaction id)
     * @param amount   amount to collect, in rupees
     * @param notes    free-form metadata stored on the order
     * @throws com.railcab.train.common.TrainException 502 when the provider is unreachable or rejects the order
     */
    PaymentOrder createOrder(String receipt, BigDecimal amount, Map<String, String> notes);

    /**
     * Fetches a payment from the provider. Used to confirm what was really paid before a booking is
     * marked PAID: the client-supplied payment id is never trusted on its own.
     */
    GatewayPayment fetchPayment(String paymentId);

    /** Checks the checkout signature over {@code orderId|paymentId}. */
    boolean verifyCheckoutSignature(String orderId, String paymentId, String signature);

    /**
     * Refunds a captured payment. Idempotent per {@code refundReference}: calling again with the same
     * reference returns the existing refund instead of creating a second one.
     *
     * @param amount rupees to refund; must not exceed what is still refundable
     */
    GatewayRefund refund(String paymentId, BigDecimal amount, String refundReference);

    /** A provider order. */
    record PaymentOrder(String orderId, BigDecimal amount, String currency, String status) {
    }

    /**
     * A provider payment.
     *
     * @param captured true once the money is actually captured
     */
    record GatewayPayment(String paymentId, String orderId, BigDecimal amount, String currency, String status,
                          boolean captured, String method) {
    }

    /** A provider refund. */
    record GatewayRefund(String refundId, String paymentId, BigDecimal amount, String status) {
    }
}
