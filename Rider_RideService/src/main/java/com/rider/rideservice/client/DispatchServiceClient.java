package com.rider.rideservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.DispatchDriverResponse;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.client.dto.ResponseEnvelope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * Outbound client for the Dispatch microservice.
 *
 * CONTRACT (reconciled against the actual Rider_DispatchService build):
 *   GET /drivers/{driverId} — driver display-info lookup (see {@link #getDriverSummary}).
 *   Dispatch, once it finds/assigns a driver, calls back INTO this service via
 *   POST /api/v1/ride/rides/{rideId}/assign-driver — see AssignDriverRequest / RideController.
 *
 * The old synchronous POST /dispatch/rides/{rideId}/search kickoff has been replaced by
 * {@code RideService} publishing a {@code RideCreatedEvent} to Kafka instead (see that event's
 * javadoc) — Dispatch now starts its own search via a Kafka consumer, not an inbound REST call
 * from this client.
 *
 * Default base URL: http://localhost:9108/api/v1 (env: DISPATCH_SERVICE_URL).
 *
 * Uses a WebFlux WebClient wrapped in a {@link ResilientCaller} and called synchronously — this
 * service's controllers are plain blocking endpoints.
 */
@Component
@Slf4j
public class DispatchServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;

    public DispatchServiceClient(WebClient webClient, ResilientCaller caller) {
        this(webClient, caller, null);
    }

    @Autowired
    public DispatchServiceClient(@Qualifier("dispatchServiceWebClient") WebClient webClient,
                                 @Qualifier("dispatchResilientCaller") ResilientCaller caller,
                                 @Value("${rider.internal.service-token:}") String serviceToken) {
        this.webClient = webClient;
        this.caller = caller;
        this.serviceToken = serviceToken;
    }

    /**
     * The driver's own UPI id from Dispatch's internal API (service token, the ride's organization), so the ride's customer can pay
     * the driver directly. Empty when the driver has none, is unknown (4xx) or the organization does not match. A read, hence
     * {@link Idempotency#SAFE}; an outage surfaces as {@link com.railcab.resilient.DownstreamUnavailableException}.
     */
    public Optional<String> getDriverUpiId(String driverId, String tenantId) {
        JsonNode answer;
        try {
            answer = caller.callBlocking(() -> webClient.get()
                            .uri(DispatchClientConstants.DRIVER_UPI_ID_PATH, driverId)
                            .headers(h -> {
                                if (serviceToken != null && !serviceToken.isBlank()) {
                                    h.set(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken);
                                }
                                if (tenantId != null && !tenantId.isBlank()) {
                                    h.set(DispatchClientConstants.TENANT_HEADER, tenantId);
                                }
                            })
                            .retrieve()
                            .bodyToMono(JsonNode.class),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            log.warn("DispatchService.getDriverUpiId got status {} for driverId {}", e.getStatusCode().value(), driverId);
            return Optional.empty();
        }
        String upiId = answer == null ? null : answer.path(DispatchClientConstants.UPI_ID_FIELD).asText(null);
        return upiId == null || upiId.isBlank() ? Optional.empty() : Optional.of(upiId);
    }

    /**
     * Looks up a driver's display info (name/phone/vehicle/photo) so {@code RideResponse} can
     * embed it directly instead of the rider app needing a second call to
     * {@code GET /drivers/{driverId}}. A read, hence {@link Idempotency#SAFE}.
     *
     * An unknown/deleted driver (a 4xx answer from Dispatch) is {@link Optional#empty()}. An outage is
     * NOT empty: it surfaces as {@link com.railcab.resilient.DownstreamUnavailableException}, which
     * {@code RideService.lookupDriverSummary} catches explicitly so the ride fetch still succeeds.
     */
    public Optional<DriverSummary> getDriverSummary(String driverId) {
        ResponseEnvelope<DispatchDriverResponse> envelope;
        try {
            envelope = caller.callBlocking(() -> webClient.get()
                            .uri(DispatchClientConstants.DRIVER_PATH, driverId)
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<DispatchDriverResponse>>() {}),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            // 4xx passes through the caller untouched: a real answer, nothing to enrich with.
            log.warn("DispatchService.getDriverSummary got status {} for driverId {}",
                    e.getStatusCode().value(), driverId);
            return Optional.empty();
        }
        DispatchDriverResponse driver = envelope != null ? envelope.object() : null;
        if (driver == null) {
            return Optional.empty();
        }
        return Optional.of(new DriverSummary(
                driver.id() != null ? driver.id() : driverId,
                driver.name(),
                driver.phoneNumber(),
                driver.vehicleType(),
                driver.vehicleNumber(),
                driver.vehicleModel(),
                driver.profileImageUrl(),
                null /* rating: not populated in this pass, see DriverSummary javadoc */));
    }
}
