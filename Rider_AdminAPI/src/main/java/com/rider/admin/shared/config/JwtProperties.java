package com.rider.admin.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.security")
public class JwtProperties {
    private String jwtSecret;
    private long expirySeconds = 900;
    private long refreshExpirySeconds = 604800;
}
