package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.payment.gateway.razorpay")
public class RazorpayGatewayProperties {
    private String baseUrl = "https://api.razorpay.com/v1";
    private String keyId = "";
    private String keySecret = "";
    private String webhookSecret = "";
}
