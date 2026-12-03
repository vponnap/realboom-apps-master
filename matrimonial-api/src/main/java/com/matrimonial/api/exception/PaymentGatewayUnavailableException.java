package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when the configured payment gateway rejects or fails our call - most commonly a
 * 401 from Razorpay because `payment.gateway.razorpay.key-id`/`key-secret` are unset or
 * wrong on this environment.
 *
 * <p>Deliberately still an error rather than a silent dev-mode success (see
 * RazorpayPaymentGatewayClient's Javadoc - a money-handling gateway must never fake a
 * completed checkout). The point of this type is only that the failure arrives as a
 * recognizable 502 with a stable errorCode the client can message sensibly, instead of
 * escaping as an unhandled exception that logs a full stack trace and returns a bare
 * INTERNAL_ERROR the user can't act on.
 */
public class PaymentGatewayUnavailableException extends ApiException {
    public PaymentGatewayUnavailableException(Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_UNAVAILABLE",
                "Payments are temporarily unavailable. Please try again later.");
        initCause(cause);
    }
}
