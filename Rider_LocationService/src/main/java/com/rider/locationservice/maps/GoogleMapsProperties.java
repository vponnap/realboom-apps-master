package com.rider.locationservice.maps;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Only consulted when {@code rider.maps.route-provider=google}. */
@Data
@Component
@ConfigurationProperties(prefix = "rider.maps.google")
public class GoogleMapsProperties {
    private String apiKey = "";
    private String baseUrl = "https://routes.googleapis.com";
    /** Places API (New), used for place search when {@code rider.maps.place-provider=google}. */
    private String placesBaseUrl = "https://places.googleapis.com";
    /** Geocoding API, used for reverse geocoding when {@code rider.maps.place-provider=google}. */
    private String geocodingBaseUrl = "https://maps.googleapis.com";
    /** Radius, in metres, of the area around the caller that place search favours. */
    private double searchRadiusMeters = 50000.0;
    /**
     * How Google weighs traffic: TRAFFIC_UNAWARE (cheapest, no live traffic), TRAFFIC_AWARE or TRAFFIC_AWARE_OPTIMAL
     * (live traffic in the ETA, billed at a higher rate per request).
     */
    private String routingPreference = "TRAFFIC_UNAWARE";
}
