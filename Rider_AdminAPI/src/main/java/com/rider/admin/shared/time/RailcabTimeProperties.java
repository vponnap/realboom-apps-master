package com.rider.admin.shared.time;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Zones AdminAPI uses to interpret zone-less timestamps and to cut business days.
 * Values are IANA region ids ({@code Asia/Kolkata}); an unknown id fails the start-up (see {@link TimeConfiguration}).
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = TimeConstants.PROPERTY_PREFIX)
public class RailcabTimeProperties {

    /** Zone of zone-less values written by Ride, Payment and NMS, and of AdminAPI's own business days. */
    @NotBlank
    private String legacyZone = TimeConstants.DEFAULT_LEGACY_ZONE;

    /** Zone in which zone-less values coming from UAM are read. */
    @NotBlank
    private String uamSourceZone = TimeConstants.DEFAULT_UAM_SOURCE_ZONE;
}
