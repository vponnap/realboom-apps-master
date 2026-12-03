package com.rider.locationservice.maps.route;

import com.fasterxml.jackson.databind.JsonNode;
import com.rider.locationservice.maps.FallbackWarning;
import com.rider.locationservice.maps.GoogleMapsProperties;
import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.dto.RoutePoint;
import com.rider.locationservice.maps.dto.RouteResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Route provider backed by the Google Routes API ({@code computeRoutes}), which replaces the legacy Directions API that
 * new Google Cloud projects cannot enable. Selected whenever {@code rider.maps.route-provider=google}.
 *
 * <p>Contract 9.1 (docs/RIDE_FLOW_FIXES_2026-11.md): when Google fails (no key, key refused, Routes API not enabled,
 * an error, a timeout) or answers with no route, the request is answered by the free OSRM provider, which itself falls
 * back to the straight-line estimate. OSRM is asked only while there is still time left in the call budget (Google
 * failed in under half of it, e.g. a quick 403), so a slow Google does not double the wait; otherwise the straight-line
 * estimate answers. The fallback is logged at most once a minute.
 *
 * <p>Only the fields the service uses are requested (field mask), which also keeps the call in the cheapest billing
 * tier; {@code rider.maps.google.routing-preference} decides whether live traffic is part of the ETA.
 */
@Component(MapsConstants.PROVIDER_GOOGLE)
@Slf4j
public class GoogleRoutesRouteProvider extends AbstractRouteProvider {

    private final GoogleMapsProperties properties;
    private final RouteProvider osrm;
    private final Duration callTimeout;
    private final FallbackWarning fallbackWarning;

    public GoogleRoutesRouteProvider(GoogleMapsProperties properties, @Qualifier("mapsWebClient") WebClient webClient,
                                     RouteCallGuard guard, @Qualifier(MapsConstants.PROVIDER_OSRM) RouteProvider osrm,
                                     Clock clock) {
        super(webClient, guard, MapsConstants.GUARD_GOOGLE_ROUTE);
        this.properties = properties;
        this.osrm = osrm;
        this.callTimeout = guard.callTimeout();
        this.fallbackWarning = new FallbackWarning(log, clock, MapsConstants.FALLBACK_WARNING_INTERVAL);
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            log.warn("Google route provider selected but rider.maps.google.api-key is empty; routes will use OSRM");
        }
    }

    @Override
    public RouteResponse route(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng,
                               boolean includeGeometry) {
        String apiKey = properties.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            fallbackWarning.warn("Google Routes", "rider.maps.google.api-key is empty");
            return osrm.route(pickupLat, pickupLng, dropLat, dropLng, includeGeometry);
        }
        long started = System.nanoTime();
        try {
            RouteResponse google = googleRoute(apiKey, pickupLat, pickupLng, dropLat, dropLng, includeGeometry);
            if (google != null) {
                return google;
            }
            fallbackWarning.warn("Google Routes", "no route in the answer");
        } catch (Exception e) {
            fallbackWarning.warn("Google Routes", describe(e));
        }
        Duration spent = Duration.ofNanos(System.nanoTime() - started);
        if (spent.compareTo(callTimeout.dividedBy(2)) < 0) {
            return osrm.route(pickupLat, pickupLng, dropLat, dropLng, includeGeometry);
        }
        return RouteMath.haversineFallback(pickupLat, pickupLng, dropLat, dropLng);
    }

    /** Google's route, or null when it answered with no route. */
    private RouteResponse googleRoute(String apiKey, Double pickupLat, Double pickupLng, Double dropLat, Double dropLng,
                                      boolean includeGeometry) {
        String fieldMask = includeGeometry
                ? MapsConstants.GOOGLE_ROUTES_FIELD_MASK
                : MapsConstants.GOOGLE_ROUTES_SUMMARY_FIELD_MASK;
        JsonNode root = post(
                properties.getBaseUrl() + MapsConstants.GOOGLE_ROUTES_PATH,
                Map.of(MapsConstants.GOOGLE_API_KEY_HEADER, apiKey,
                        MapsConstants.GOOGLE_FIELD_MASK_HEADER, fieldMask),
                requestBody(pickupLat, pickupLng, dropLat, dropLng));

        JsonNode firstRoute = root != null && root.path("routes").isArray() && root.path("routes").size() > 0
                ? root.path("routes").get(0)
                : null;
        if (firstRoute == null) {
            return null;
        }

        double distanceKm = firstRoute.path("distanceMeters").asDouble() / 1000.0;
        double durationMinutes = parseDurationSeconds(firstRoute.path("duration").asText("")) / 60.0;
        List<RoutePoint> geometry = decodePolyline(firstRoute.path("polyline").path("encodedPolyline").asText(""));

        return RouteResponse.builder()
                .distanceKm(RouteMath.round(distanceKm))
                .durationMinutes(RouteMath.round(RouteMath.durationMinutesOrEstimate(distanceKm, durationMinutes)))
                .geometry(geometry)
                .build();
    }

    private Map<String, Object> requestBody(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {
        return Map.of(
                "origin", waypoint(pickupLat, pickupLng),
                "destination", waypoint(dropLat, dropLng),
                "travelMode", MapsConstants.GOOGLE_TRAVEL_MODE_DRIVE,
                "routingPreference", properties.getRoutingPreference());
    }

    private static Map<String, Object> waypoint(Double lat, Double lng) {
        return Map.of("location", Map.of("latLng", Map.of("latitude", lat, "longitude", lng)));
    }

    /**
     * Google writes a duration (protobuf Duration in JSON) as seconds with a trailing "s", for example "165s" or
     * "165.5s"; a missing or unreadable one is 0 (and then estimated from the distance).
     */
    static double parseDurationSeconds(String duration) {
        if (duration == null || duration.isBlank()) {
            return 0;
        }
        String number = duration.trim();
        if (number.endsWith("s")) {
            number = number.substring(0, number.length() - 1);
        }
        try {
            return Double.parseDouble(number);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String describe(Exception e) {
        if (e instanceof WebClientResponseException http) {
            return "HTTP " + http.getStatusCode().value();
        }
        return e.getClass().getSimpleName();
    }

    // Google's encoded polyline algorithm format:
    // https://developers.google.com/maps/documentation/utilities/polylinealgorithm
    private List<RoutePoint> decodePolyline(String encoded) {
        List<RoutePoint> points = new ArrayList<>();
        if (encoded == null || encoded.isBlank()) {
            return points;
        }
        int index = 0, len = encoded.length();
        int lat = 0, lng = 0;
        while (index < len) {
            int result = 1, shift = 0, b;
            do {
                b = encoded.charAt(index++) - 63 - 1;
                result += b << shift;
                shift += 5;
            } while (b >= 0x1f);
            lat += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

            result = 1;
            shift = 0;
            do {
                b = encoded.charAt(index++) - 63 - 1;
                result += b << shift;
                shift += 5;
            } while (b >= 0x1f);
            lng += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

            points.add(new RoutePoint(lat / 1e5, lng / 1e5));
        }
        return points;
    }
}
