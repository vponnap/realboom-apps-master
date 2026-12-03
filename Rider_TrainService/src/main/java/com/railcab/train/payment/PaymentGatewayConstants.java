package com.railcab.train.payment;

/** Fixed values of the Razorpay payment gateway adapter. */
final class PaymentGatewayConstants {

    private PaymentGatewayConstants() {
    }

    /** Each Razorpay SDK call runs on its own thread and is abandoned after this many seconds. */
    static final int CALL_TIMEOUT_SECONDS = 20;
    static final String CURRENCY = "INR";
    /** Note key carrying our refund reference on a Razorpay refund, used to find it again after an unclear outcome. */
    static final String REFUND_REFERENCE_NOTE = "refundReference";
    /** Razorpay rejects order receipts longer than 40 characters. */
    static final int MAX_RECEIPT_LENGTH = 40;
    static final int REFUND_PAGE_SIZE = 100;
    static final String NOT_CONFIGURED = "Payment service is not configured";
}
