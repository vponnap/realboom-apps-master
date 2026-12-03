package com.railcab.config.qa.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for sending the domain audit events of the Test Case Studio to Rider_AuditService
 * ({@code railcab.config.qa.audit.*}). Switched off by default: the events are always written to the log, and sent to the
 * audit service only when this is on. When on, the address of the audit service is required, and the shared service token
 * ({@code rider.internal.service-token}) is used as the credential.
 *
 * @param enabled whether events are sent to the audit service
 * @param baseUrl address of the audit service, for example {@code http://audit.internal:9112}
 * @param timeout how long one call may take
 */
@ConfigurationProperties(prefix = "railcab.config.qa.audit")
public record QaAuditProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String baseUrl,
        @DefaultValue("3s") Duration timeout) {

    public QaAuditProperties {
        if (enabled) {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new IllegalStateException("railcab.config.qa.audit.base-url is required when railcab.config.qa.audit.enabled=true");
            }
            if (timeout == null || timeout.isNegative() || timeout.isZero()) {
                throw new IllegalStateException("railcab.config.qa.audit.timeout must be positive");
            }
        }
    }
}
