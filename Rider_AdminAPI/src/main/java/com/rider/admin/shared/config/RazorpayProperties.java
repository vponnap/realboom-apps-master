package com.rider.admin.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.razorpay")
public class RazorpayProperties {
    private String keyId;
    private String keySecret;
    private String webhookSecret;
    /** Base URL of the payment gateway-backend (e.g. http://35.154.15.238:9005/api/payment). */
    private String gatewayUrl;
}
