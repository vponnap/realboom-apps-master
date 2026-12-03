package com.rider.dispatchservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.AssignDriverRequest;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * HTTP client for the Ride service. This service does not own the ride/booking record —
 * it reads ride details and reports match/accept outcomes over HTTP instead of mutating
 * a ride_requests row directly.
 *
 * Uses WebClient (spring-boot-starter-webflux) purely as an HTTP client. Every call goes through a
 * {@link ResilientCaller} (timeout, bulkhead, circuit breaker, retry) and is then awaited, so a Ride
 * outage surfaces as {@link com.railcab.resilient.DownstreamUnavailableException} (HTTP 503 via
 * GlobalExceptionHandler) instead of a hung call or a misleading 400.
 *
 * {@code GET /rides/{id}} and both assign calls are SAFE (retried): on the Ride side
 * {@code assign-driver} for the same driver on a DRIVER_ASSIGNED/DRIVER_ACCEPTED ride and
 * {@code accept} on an already DRIVER_ACCEPTED ride are no-op successes (see RideService), so repeating
 * either call, or the pair, cannot double-assign or regenerate the pickup OTP.
 *
 * Assumed contract (see README.md):
 *  GET  {RIDE_SERVICE_URL}/api/v1/ride/rides/{rideId}                     -> {id, status, pickupLat, pickupLng, vehicleType}
 *  POST {RIDE_SERVICE_URL}/api/v1/ride/rides/{rideId}/assign-driver        body {driverId, pickupDistanceKm}
 *  POST {RIDE_SERVICE_URL}/api/v1/ride/rides/{rideId}/accept
 */
@Component
@Slf4j
public class RideServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public RideServiceClient(@Qualifier("rideServiceWebClient") WebClient webClient,
                             @Qualifier("rideResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * @throws NotFoundException if the ride does not exist
     * @throws com.railcab.resilient.DownstreamUnavailableException if Ride could not answer
     */
    public RideDetails getRide(String rideId) {
        try {
            RideDetails details = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.RIDE_BY_ID_PATH, rideId)
                    .retrieve()
                    .bodyToMono(RideDetails.class), Idempotency.SAFE);
            if (details == null) {
                throw new NotFoundException("Ride not found: " + rideId);
            }
            return details;
        } catch (WebClientResponseException.NotFound e) {
            throw new NotFoundException("Ride not found: " + rideId);
        } catch (WebClientResponseException e) {
            log.error("Ride service rejected GET /rides/{}: {}", rideId, e.getStatusCode());
            throw new BookingException("Ride service rejected the request for ride " + rideId);
        }
    }

    /**
     * Assigns the driver, then marks the ride accepted. Each call is idempotent on the Ride side and
     * retried on transient failure. If the second still fails the exception propagates and the caller
     * rolls back; a later retry of the whole sequence converges (assign-driver for the same driver is a
     * no-op, accept finishes the job).
     *
     * @param pickupDistanceKm the driver's distance to the pickup when offered, null when unknown (left out of the body)
     * @throws NotFoundException if the ride does not exist
     * @throws com.railcab.resilient.DownstreamUnavailableException if Ride stays unreachable
     */
    public void assignDriver(String rideId, String driverId, Double pickupDistanceKm) {
        try {
            caller.callBlocking(() -> webClient.post()
                    .uri(ClientConstants.RIDE_ASSIGN_DRIVER_PATH, rideId)
                    .bodyValue(new AssignDriverRequest(driverId, pickupDistanceKm))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
            caller.callBlocking(() -> webClient.post()
                    .uri(ClientConstants.RIDE_ACCEPT_PATH, rideId)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (WebClientResponseException.NotFound e) {
            throw new NotFoundException("Ride not found: " + rideId);
        } catch (WebClientResponseException e) {
            log.error("Ride service rejected assign/accept for ride {} (driverId={}): {}",
                    rideId, driverId, e.getStatusCode());
            throw new BookingException("Ride service rejected driver assignment for ride " + rideId);
        }
    }
}
