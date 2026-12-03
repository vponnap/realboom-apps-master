package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where Rider_NMS is. All member and staff notifications (push, email, SMS) are delivered by NMS. */
@Data
@ConfigurationProperties(prefix = "app.nms")
public class NmsProperties {

    /** Base URL of NMS, without the {@code /api/v1/nms} prefix. */
    private String baseUrl = "http://localhost:9111";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 5000;
}
