package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.payment.gateway.payu")
public class PayuGatewayProperties {
    private String paymentUrl = "https://test.payu.in/_payment";
    private String postServiceUrl = "https://test.payu.in/merchant/postservice.php?form=2";
    private String checkoutBaseUrl = "https://test.payu.in";
    private String key = "";
    private String salt = "";
    private String saltV1 = "";
    private String saltV2 = "";
    private String successUrl = "";
    private String failureUrl = "";

    /** Falls back to the legacy single salt when a versioned one isn't configured. */
    public String resolveSaltV1() {
        return saltV1.isBlank() ? salt : saltV1;
    }
}
