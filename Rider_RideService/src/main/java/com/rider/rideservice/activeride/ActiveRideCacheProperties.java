package com.rider.rideservice.activeride;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Short cache of a driver's active ride and a ride's status ({@code rider.ride.active-cache.*}). */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "rider.ride.active-cache")
public class ActiveRideCacheProperties {

    private boolean enabled = true;

    /** How long an entry is trusted; entries are also cleared on every ride lifecycle change. */
    @NotNull
    private Duration ttl = Duration.ofSeconds(8);
}
