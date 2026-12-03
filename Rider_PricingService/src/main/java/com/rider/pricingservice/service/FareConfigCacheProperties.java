package com.rider.pricingservice.service;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** In-memory cache of each organization's active fare configuration ({@code rider.pricing.fare-config-cache.*}). */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "rider.pricing.fare-config-cache")
public class FareConfigCacheProperties {

    private boolean enabled = true;

    /** How long an organization's active configuration is reused before it is read again. */
    @NotNull
    private Duration ttl = Duration.ofSeconds(30);

    /** Most organizations held at once; when full the cache is cleared and refills. */
    @Min(1)
    private int maxEntries = 1000;
}
