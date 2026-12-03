package com.matrimonial.api.service.payment.gateway;

import com.matrimonial.api.domain.DomainEnums;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pure translation between Rider_PaymentService's responses and this app's types. */
final class PaymentServiceMapping {

    private PaymentServiceMapping() {
    }

    /** The payment service's lifecycle status as this app's status: money received counts as SUCCEEDED, even if later refunded. */
    static DomainEnums.PaymentStatus status(String paymentServiceStatus) {
        String status = paymentServiceStatus == null ? "" : paymentServiceStatus.toUpperCase(Locale.ROOT);
        return switch (status) {
            case PaymentGatewayConstants.STATUS_CAPTURED, PaymentGatewayConstants.STATUS_SETTLED, PaymentGatewayConstants.STATUS_REFUNDED,
                 PaymentGatewayConstants.STATUS_PARTIALLY_REFUNDED, PaymentGatewayConstants.STATUS_REVERSED -> DomainEnums.PaymentStatus.SUCCEEDED;
            case PaymentGatewayConstants.STATUS_FAILED -> DomainEnums.PaymentStatus.FAILED;
            case PaymentGatewayConstants.STATUS_CANCELLED -> DomainEnums.PaymentStatus.CANCELLED;
            case PaymentGatewayConstants.STATUS_EXPIRED -> DomainEnums.PaymentStatus.EXPIRED;
            default -> DomainEnums.PaymentStatus.PENDING;
        };
    }

    /** Publishable widget values from a Razorpay order, or null when the response has none. */
    static Map<String, String> clientParams(Map<String, Object> razorpayOrder) {
        if (razorpayOrder == null || razorpayOrder.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<>();
        razorpayOrder.forEach((key, value) -> {
            if (value != null) {
                params.put(key, String.valueOf(value));
            }
        });
        return params;
    }

    /** The target URL of a hosted checkout in a generic gateway session, or null. */
    static String redirectUrl(Map<String, Object> gatewaySession) {
        if (gatewaySession == null) {
            return null;
        }
        if (gatewaySession.get("checkoutConfig") instanceof Map<?, ?> config && config.get("action") != null) {
            return String.valueOf(config.get("action"));
        }
        for (String key : new String[] {"redirectUrl", "paymentUrl", "checkoutUrl", "url"}) {
            if (gatewaySession.get(key) != null) {
                return String.valueOf(gatewaySession.get(key));
            }
        }
        return null;
    }

    /** The auto-submitted form fields of a form-post checkout in a generic gateway session, or null. */
    static Map<String, String> formFields(Map<String, Object> gatewaySession) {
        if (gatewaySession == null || !(gatewaySession.get("checkoutConfig") instanceof Map<?, ?> config)
                || !(config.get("fields") instanceof Map<?, ?> fields)) {
            return null;
        }
        Map<String, String> result = new HashMap<>();
        fields.forEach((key, value) -> result.put(String.valueOf(key), value == null ? "" : String.valueOf(value)));
        return result;
    }
}
