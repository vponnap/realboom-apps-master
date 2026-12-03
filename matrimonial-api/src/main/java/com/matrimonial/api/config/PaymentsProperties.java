package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where Rider_PaymentService is; it takes and refunds the money, this app keeps only its own transactions and entitlements. */
@Data
@ConfigurationProperties(prefix = "app.payments")
public class PaymentsProperties {

    /** Base URL of Rider_PaymentService, without the {@code /api/v1/payment} prefix. */
    private String baseUrl = "http://localhost:9113";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 8000;
}
