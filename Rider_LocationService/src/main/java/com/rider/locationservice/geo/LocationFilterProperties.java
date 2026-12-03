package com.rider.locationservice.geo;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "rider.geo.location-filter")
public class LocationFilterProperties {
    /** Explicit off-switch — this runs on the hottest path in the system (every driver ping). */
    private boolean enabled = true;
    /** Above this implied speed between consecutive pings, treat the new point as a likely GPS glitch. */
    private double maxPlausibleSpeedKmh = 150.0;
}
