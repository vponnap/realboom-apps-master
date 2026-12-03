package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.payment.gateway.toucan")
public class ToucanGatewayProperties {
    private String baseUrl = "https://pay.toucanpay.in";
    private Merchant merchant = new Merchant();

    @Data
    public static class Merchant {
        private String token = "";
        private String currency = "INR";
        private String terminal = "";
        private String merchantNumber = "";
        private String url = "";
    }
}
