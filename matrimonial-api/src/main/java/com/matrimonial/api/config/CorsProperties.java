package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Dev-friendly default (any localhost port) since local browser-based clients
 * (Flutter web via `flutter run -d chrome`, a future Angular web client) use
 * random or varying ports - tighten to explicit origins for any real deployment.
 */
@Data
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {
    private List<String> allowedOriginPatterns = List.of("http://localhost:*", "http://127.0.0.1:*");
}
