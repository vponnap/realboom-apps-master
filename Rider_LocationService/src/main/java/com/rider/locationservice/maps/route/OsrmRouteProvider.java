package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.MapsConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.dto.RoutePoint;
import com.rider.locationservice.maps.dto.RouteResponse;
import com.rider.locationservice.shared.exception.LocationServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Default route provider — free, no API key required. Selected whenever
 * {@code rider.maps.route-provider} is "osrm" (the default) or unset.
 */
@Component(MapsConstants.PROVIDER_OSRM)
@Slf4j
public class OsrmRouteProvider extends AbstractRouteProvider {

    private final MapsProperties properties;

    public OsrmRouteProvider(MapsProperties properties, @Qualifier("mapsWebClient") WebClient webClient,
                             RouteCallGuard guard) {
        super(webClient, guard, MapsConstants.GUARD_OSRM_ROUTE);
        this.properties = properties;
    }

    @Override
    public RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng,
                               boolean includeGeometry) {
        try {
            String coordinates = pickupLng + "," + pickupLat + ";" + dropLng + "," + dropLat;
            UriComponentsBuilder builder = UriComponentsBuilder
                    .fromHttpUrl(properties.getOsrmBaseUrl())
                    .path(MapsConstants.OSRM_ROUTE_PATH)
                    .path(coordinates);
            if (includeGeometry) {
                builder.queryParam(MapsConstants.OSRM_PARAM_OVERVIEW, MapsConstants.OSRM_OVERVIEW_FULL)
                        .queryParam(MapsConstants.OSRM_PARAM_GEOMETRIES, MapsConstants.OSRM_GEOMETRIES_GEOJSON);
            } else {
                builder.queryParam(MapsConstants.OSRM_PARAM_OVERVIEW, MapsConstants.OSRM_OVERVIEW_NONE);
            }
            String url = builder.toUriString();

            JsonNode root = get(url);
            JsonNode firstRoute = root.path("routes").isArray() && root.path("routes").size() > 0
                    ? root.path("routes").get(0)
                    : null;
            if (firstRoute == null || root.path("code").asText("").equals(MapsConstants.OSRM_CODE_NO_ROUTE)) {
                throw new LocationServiceException("No route found between pickup and drop");
            }

            List<RoutePoint> geometry = new ArrayList<>();
            for (JsonNode coordinate : firstRoute.path("geometry").path("coordinates")) {
                if (coordinate.isArray() && coordinate.size() >= 2) {
                    geometry.add(new RoutePoint(coordinate.get(1).asDouble(), coordinate.get(0).asDouble()));
                }
            }

            return RouteResponse.builder()
                    .distanceKm(RouteMath.round(firstRoute.path("distance").asDouble() / 1000.0))
                    .durationMinutes(RouteMath.round(RouteMath.durationMinutesOrEstimate(
                            firstRoute.path("distance").asDouble() / 1000.0, firstRoute.path("duration").asDouble() / 60.0)))
                    .geometry(geometry)
                    .build();
        } catch (LocationServiceException e) {
            throw e;
        } catch (Exception e) {
            log.warn("OSRM route unavailable, using haversine estimate: {}", e.getMessage());
            return RouteMath.haversineFallback(pickupLat, pickupLng, dropLat, dropLng);
        }
    }
}
