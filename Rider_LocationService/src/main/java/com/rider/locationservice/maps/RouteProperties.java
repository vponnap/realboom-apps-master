package com.rider.locationservice.maps;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Routing call budget and the route-summary cache ({@code rider.maps.route.*}). */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "rider.maps.route")
public class RouteProperties {

    /**
     * Longest a route provider call may take before the straight-line estimate is returned. Kept below Ride's 3 s
     * call budget to Location, so Ride gets an answer (real or estimated) instead of timing out and retrying.
     */
    @Min(100)
    private long callTimeoutMs = 2500;

    @NotNull
    private Cache cache = new Cache();

    /** Redis cache of distance and duration (never geometry) per rounded pickup/drop pair. */
    @Data
    public static class Cache {
        private boolean enabled = true;
        @NotNull
        private Duration ttl = Duration.ofMinutes(10);
        /** Decimal places the coordinates are rounded to for the key: 4 is about 11 m. */
        @Min(1)
        @Max(6)
        private int coordinateDecimals = 4;
    }
}
