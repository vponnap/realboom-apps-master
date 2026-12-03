package com.rider.admin.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {
    private String allowedOrigins = "http://localhost:4200";
}
