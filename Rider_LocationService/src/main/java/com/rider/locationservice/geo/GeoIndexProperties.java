package com.rider.locationservice.geo;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "rider.geo")
public class GeoIndexProperties {
    /** H3 resolution for driver indexing. 7 ~= 1.22km average hexagon edge — urban dispatch granularity. */
    private int h3Resolution = 7;
    /** Default search radius used by nearby-driver queries when the caller doesn't specify one. */
    private double surgeRadiusKm = 2.0;
}
