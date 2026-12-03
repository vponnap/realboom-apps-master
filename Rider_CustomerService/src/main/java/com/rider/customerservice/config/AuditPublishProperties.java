package com.rider.customerservice.config;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Where and whether domain audit events are delivered ({@code rider.audit.publish.*}). */
@Data
@Validated
@Component
@ConfigurationProperties(prefix = "rider.audit.publish")
public class AuditPublishProperties {

    /** Master switch; when false events are only logged. */
    private boolean enabled = true;

    /** Base URL of Rider_AuditService (no path). */
    @NotBlank
    private String url = "http://localhost:9106";
}
