package com.railcab.reports.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Credential accepted on the service-to-service paths ({@code /api/v1/reports/internal/**}) of this service
 * ({@code railcab.reports.internal.*}).
 *
 * @param serviceToken value of the {@code X-Rider-Service-Token} header (the platform's shared service token, the same
 *                     {@code RIDER_INTERNAL_SERVICE_TOKEN} the sibling services use); empty disables the internal paths
 *                     (they answer 401 to everyone)
 */
@ConfigurationProperties(prefix = "railcab.reports.internal")
public record InternalAuthProperties(@DefaultValue("") String serviceToken) {
}
