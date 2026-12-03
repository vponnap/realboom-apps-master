package com.rider.rideservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.dto.DriverPosition;
import com.rider.rideservice.client.dto.ResponseEnvelope;
import com.rider.rideservice.client.dto.RouteRequest;
import com.rider.rideservice.client.dto.RouteResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * Outbound client for the Location microservice's routing proxy. This service needs
 * distance/duration between pickup and drop before it can call Pricing's /pricing/estimate
 * (distanceKm/durationMinutes are required there) — per HLD step 6 ("Backend calls routing
 * provider") happening before step 7 ("Pricing calculates estimate").
 *
 * POST /internal/location/route (service token) -> ResponseEnvelope&lt;RouteResponse&gt; (Location wraps every
 * response in {status, object, errorMsg}, same as Pricing/Dispatch).
 *
 * Default base URL: http://localhost:9110/api/v1 (env: LOCATION_SERVICE_URL).
 *
 * Runs through a {@link ResilientCaller}; the route lookup is a pure computation, hence
 * {@link Idempotency#SAFE}.
 */
@Component
@Slf4j
public class LocationServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    @Autowired
    public LocationServiceClient(@Qualifier("locationServiceWebClient") WebClient webClient,
                                 @Qualifier("locationResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * @return the route; empty only when Location answered but had no route
     * @throws com.railcab.resilient.DownstreamUnavailableException if Location could not answer. Not
     *         swallowed here: {@code RideCreationService} proceeds without route data and logs why.
     */
    public Optional<RouteResponse> getRoute(Double pickupLat, Double pickupLng, Double dropLat, Double dropLng) {
        ResponseEnvelope<RouteResponse> envelope = caller.callBlocking(() -> webClient.post()
                        .uri(LocationClientConstants.ROUTE_PATH)
                        .bodyValue(new RouteRequest(pickupLat, pickupLng, dropLat, dropLng))
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<RouteResponse>>() {}),
                Idempotency.SAFE);
        return envelope != null ? Optional.ofNullable(envelope.object()) : Optional.empty();
    }

    /**
     * The driver's latest position held by Location, read as the ride's organization ({@code X-Tenant-Id} when the ride
     * has one, so another organization's driver is never returned). A read, hence {@link Idempotency#SAFE}.
     *
     * @param tenantId the ride's organization, null for a ride stored before organizations
     * @return the position; empty when Location knows none (404) or answered without one
     * @throws com.railcab.resilient.DownstreamUnavailableException if Location could not answer. Not swallowed here:
     *         the caller decides what "no answer" means (the trip checks treat it as no position).
     */
    public Optional<DriverPosition> getDriverPosition(String driverId, String tenantId) {
        ResponseEnvelope<DriverPosition> envelope;
        try {
            envelope = caller.callBlocking(() -> webClient.get()
                            .uri(LocationClientConstants.DRIVER_POSITION_PATH, driverId)
                            .headers(headers -> {
                                if (tenantId != null && !tenantId.isBlank()) {
                                    headers.set(TenantIdPropagation.HEADER, tenantId);
                                }
                            })
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<DriverPosition>>() {}),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            // A 4xx passes through the caller untouched: 404 is a real "no known position".
            if (e.getStatusCode().value() != HttpStatus.NOT_FOUND.value()) {
                log.warn("Location driver position for {} answered {}", driverId, e.getStatusCode().value());
            }
            return Optional.empty();
        }
        DriverPosition position = envelope != null ? envelope.object() : null;
        if (position == null || position.lat() == null || position.lng() == null) {
            return Optional.empty();
        }
        return Optional.of(position);
    }
}
