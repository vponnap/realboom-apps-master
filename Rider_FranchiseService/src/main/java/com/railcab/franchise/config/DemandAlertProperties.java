package com.railcab.franchise.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The demand alert ({@code franchise.demand-alert.*}, env {@code FRANCHISE_DEMANDALERT_*}). The job only runs when
 * {@code enabled} is on (off by default). The threshold, window, repeat period and recipients are the defaults: each
 * organization can change them in Rider_ConfigService ({@code franchise.demandAlert.*}) once the live Config client is on
 * ({@code franchise.config.live.enabled}).
 *
 * @param enabled          run the alert job at all
 * @param threshold        votes a place needs within the window; 0 switches the alert off
 * @param windowDays       the days the votes are counted over
 * @param repeatDays       the days before the same place and application are reported again
 * @param recipients       comma-separated addresses; empty means the organization's support email
 * @param maxOrganizations most organizations one run looks at
 * @param maxPlaces        most places one run reports per organization (the rest follow in the next run)
 */
@Validated
@ConfigurationProperties(prefix = "franchise.demand-alert")
public record DemandAlertProperties(@DefaultValue("false") boolean enabled,
                                    @DefaultValue("25") @Min(0) int threshold,
                                    @DefaultValue("30") @Min(1) @Max(365) int windowDays,
                                    @DefaultValue("30") @Min(1) @Max(365) int repeatDays,
                                    @DefaultValue("") String recipients,
                                    @DefaultValue("500") @Min(1) int maxOrganizations,
                                    @DefaultValue("50") @Min(1) int maxPlaces) {
}
