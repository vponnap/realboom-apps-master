package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.verification")
public class VerificationProperties {
    private String baseUrl = "http://localhost:8080/api/v1/matrimony/auth/verify";
    private long expirySeconds = 86_400;
}
