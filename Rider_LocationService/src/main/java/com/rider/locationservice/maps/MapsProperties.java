package com.rider.locationservice.maps;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "rider.maps")
public class MapsProperties {
    private String photonBaseUrl = "https://photon.komoot.io";
    private String osrmBaseUrl = "https://router.project-osrm.org";
    private String userAgent = "rider/1.0 maps-integration";
    /** When non-empty, search results are restricted to this country name (e.g. "India"). */
    private String countryFilter = "";
    /** Which {@code RouteProvider} bean handles route(): "osrm" (default) or "google". */
    private String routeProvider = MapsConstants.PROVIDER_OSRM;
    /** Which {@code PlaceProvider} bean handles search and reverse geocoding: "photon" (default) or "google". */
    private String placeProvider = MapsConstants.PROVIDER_PHOTON;
}
