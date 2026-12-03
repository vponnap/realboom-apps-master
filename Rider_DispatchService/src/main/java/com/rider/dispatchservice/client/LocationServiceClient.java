package com.rider.dispatchservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.NearbyDriverLocation;
import com.rider.dispatchservice.client.dto.ResponseEnvelope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Optional;

/**
 * HTTP client for the Location service. This service owns GPS coordinate storage and
 * spatial (H3/geo-index) search; Dispatch calls it for nearby-driver candidates rather
 * than querying any coordinate store itself.
 *
 * Uses WebClient (spring-boot-starter-webflux) purely as an HTTP client, wrapped in a
 * {@link ResilientCaller}. The search is a read, so it is SAFE and retried on transient failure.
 *
 * An outage is NOT an empty result: it surfaces as
 * {@link com.railcab.resilient.DownstreamUnavailableException} so the dispatch engine can tell
 * "Location is down" apart from "no drivers nearby". An empty list means Location answered with none.
 *
 * Contract (reconciled against the actual Rider_LocationService build): GET
 * {LOCATION_SERVICE_URL}/api/v1/location/drivers/nearby?lat=..&lng=..&radiusKm=..&vehicleType=..
 * returns ResponseEnvelope&lt;List&lt;NearbyDriverLocation&gt;&gt; — Location wraps every
 * response in {status, object, errorMsg}, same as this service's own endpoints.
 */
@Component
@Slf4j
public class LocationServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public LocationServiceClient(@Qualifier("locationServiceWebClient") WebClient webClient,
                                 @Qualifier("locationResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * @param limit most drivers to return, nearest first; null for all of them
     * @return nearby drivers; empty only when Location answered that there are none
     * @throws com.railcab.resilient.DownstreamUnavailableException if Location could not answer
     */
    public List<NearbyDriverLocation> findNearbyDrivers(double lat, double lng, double radiusKm, String vehicleType,
                                                        Integer limit) {
        ResponseEnvelope<List<NearbyDriverLocation>> envelope = caller.callBlocking(() -> webClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path(ClientConstants.LOCATION_NEARBY_DRIVERS_PATH)
                                .queryParam("lat", lat)
                                .queryParam("lng", lng)
                                .queryParam("radiusKm", radiusKm)
                                .queryParamIfPresent("vehicleType", Optional.ofNullable(vehicleType))
                                .queryParamIfPresent("limit", Optional.ofNullable(limit))
                                .build())
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<List<NearbyDriverLocation>>>() {}),
                Idempotency.SAFE);
        return envelope != null && envelope.object() != null ? envelope.object() : List.of();
    }
}
