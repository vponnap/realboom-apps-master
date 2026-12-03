package com.railcab.franchise.config;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The clock every service uses, so tests can control time. Its zone is the organization's business zone
 * ({@code franchise.business-zone}, Asia/Kolkata unless configured): "today" for a rule's effective days, the day a rule is looked
 * up for and the days of a ledger filter are days in that zone, not UTC days, so a rule that starts today is in force from
 * midnight local time. Moments (the instants stored and compared) do not depend on the zone.
 */
@Configuration
public class ClockConfig {

    /** The zone used when none is configured. */
    public static final String DEFAULT_BUSINESS_ZONE = "Asia/Kolkata";

    @Bean
    public Clock clock(@Value("${franchise.business-zone:" + DEFAULT_BUSINESS_ZONE + "}") String businessZone) {
        return businessClock(businessZone);
    }

    /**
     * The system clock in the given zone.
     *
     * @throws IllegalStateException for a zone name that does not exist, so a typo stops the service at start-up instead of
     *                               silently moving every rule day
     */
    static Clock businessClock(String businessZone) {
        String name = businessZone == null || businessZone.isBlank() ? DEFAULT_BUSINESS_ZONE : businessZone.trim();
        try {
            return Clock.system(ZoneId.of(name));
        } catch (DateTimeException e) {
            throw new IllegalStateException("franchise.business-zone is not a time zone: " + name, e);
        }
    }
}
