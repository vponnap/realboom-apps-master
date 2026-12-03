package com.rider.customerservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.client.dto.RideActiveResponse;
import com.rider.customerservice.client.dto.RideDetailResponse;
import com.rider.customerservice.client.dto.RideServiceApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * HTTP client for Rider_RideService's {@code GET /rides/active?customerId=} and
 * {@code GET /rides/{rideId}} — the former backs {@code CustomerService#deleteAccount}'s
 * account-deletion safety guard, the latter backs {@code InvoiceService}'s ride-detail lookup.
 * Mirrors Rider_DispatchService/Rider_CustomerService's DmsServiceClient pattern (same
 * WebClient/timeout/.block() idiom).
 *
 * Contract (see Rider_RideService's own RideController/RideService#findActiveRide):
 *   GET {RIDE_SERVICE_URL}/api/v1/ride/rides/active?customerId=
 *       -> 200 RideServiceApiResponse{status, object: {hasActiveRide, rideId?}, errorMsg}
 * Sent with the shared service token ({@code X-Rider-Service-Token}): Ride answers for an arbitrary
 * {@code customerId} only to the service identity (a user token is limited to its own id).
 *
 * Uses WebClient purely as an HTTP client, called synchronously via .block() — this service's
 * own controllers remain plain blocking @RestController endpoints.
 *
 * Unlike DmsServiceClient (which maps its own failures straight to an HTTP status via
 * DmsIntegrationException), a failure here is raised as {@link RideServiceIntegrationException}
 * and left for the caller to translate into whatever failure mode fits its own use (fail-closed
 * for the account-deletion guard, a 404/502-style customer-facing error for the invoice lookup).
 */
@Component
@Slf4j
public class RideServiceClient {

    private final WebClient webClient;

    private final ResilientCaller caller;

    /** Shared service credential sent on the active-ride check; blank sends none (tests, local setups). */
    private final String serviceToken;

    /** A client that sends no service credential (the active-ride check then needs Ride to accept the call another way). */
    public RideServiceClient(WebClient webClient, ResilientCaller caller) {
        this(webClient, caller, null);
    }

    /**
     * @param serviceToken {@code rider.internal.service-token}: Rider_RideService answers {@code GET /rides/active} for
     *                     a given {@code customerId} only to the service identity (a user token is limited to its own id)
     */
    @org.springframework.beans.factory.annotation.Autowired
    public RideServiceClient(@Qualifier("rideServiceWebClient") WebClient webClient,
                             @Qualifier("rideResilientCaller") ResilientCaller caller,
                             @org.springframework.beans.factory.annotation.Value("${rider.internal.service-token:}")
                             String serviceToken) {
        this.webClient = webClient;
        this.caller = caller;
        this.serviceToken = serviceToken;
    }

    /**
     * GET /rides/{rideId} — unlike /rides/active, this returns RideResponse's shape directly
     * with no {status,object} envelope (see RideDetailResponse's javadoc), and requires a
     * valid bearer JWT (RideController has no permitAll matcher for this path). Forwards the
     * caller's own Authorization header rather than minting a service identity, same choice
     * and same shared-jwt.secret reasoning as WalletServiceClient#getBalance.
     */
    public RideDetailResponse getRide(String rideId, String authorizationHeader) {
        try {
            RideDetailResponse response = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.RIDE_BY_ID_PATH, rideId)
                    .headers(headers -> applyAuthHeader(headers, authorizationHeader))
                    .retrieve()
                    .bodyToMono(RideDetailResponse.class), Idempotency.SAFE);
            if (response == null) {
                throw new RideServiceIntegrationException("Ride service returned an empty response for rideId=" + rideId);
            }
            return response;
        } catch (RideServiceIntegrationException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Ride service ride lookup rejected for rideId={}: {} {}",
                    rideId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new RideServiceIntegrationException("Ride service rejected the ride lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("Ride service ride lookup failed for rideId={}: {}", rideId, e.getMessage());
            throw new RideServiceIntegrationException("Unable to reach the ride service to look up this ride.");
        }
    }

    /**
     * As {@link #getRide}, but a ride Ride does not know (404, also a ride of another organization) is an empty result
     * instead of an error. An outage still surfaces as {@link DownstreamUnavailableException}, any other rejection as
     * {@link RideServiceIntegrationException}: neither is ever turned into an empty result.
     */
    public Optional<RideDetailResponse> findRide(String rideId, String authorizationHeader) {
        try {
            RideDetailResponse response = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.RIDE_BY_ID_PATH, rideId)
                    .headers(headers -> applyAuthHeader(headers, authorizationHeader))
                    .retrieve()
                    .bodyToMono(RideDetailResponse.class), Idempotency.SAFE);
            if (response == null) {
                throw new RideServiceIntegrationException("Ride service returned an empty response for rideId=" + rideId);
            }
            return Optional.of(response);
        } catch (WebClientResponseException.NotFound e) {
            return Optional.empty();
        } catch (RideServiceIntegrationException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Ride service ride lookup rejected for rideId={}: {} {}",
                    rideId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new RideServiceIntegrationException("Ride service rejected the ride lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("Ride service ride lookup failed for rideId={}: {}", rideId, e.getMessage());
            throw new RideServiceIntegrationException("Unable to reach the ride service to look up this ride.");
        }
    }

    private void applyAuthHeader(HttpHeaders headers, String authorizationHeader) {
        if (StringUtils.hasText(authorizationHeader)) {
            headers.set(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
    }

    public boolean hasActiveRide(String customerId) {
        try {
            RideServiceApiResponse<RideActiveResponse> response = caller.callBlocking(() -> webClient.get()
                    .uri(uriBuilder -> uriBuilder.path(ClientConstants.RIDE_ACTIVE_PATH)
                            .queryParam("customerId", customerId)
                            .build())
                    .headers(headers -> {
                        if (StringUtils.hasText(serviceToken)) {
                            headers.set(ClientConstants.SERVICE_TOKEN_HEADER, serviceToken);
                        }
                    })
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<RideServiceApiResponse<RideActiveResponse>>() {}),
                    Idempotency.SAFE);
            if (response == null || response.object() == null) {
                throw new RideServiceIntegrationException(
                        "Ride service returned an empty response for customerId=" + customerId);
            }
            return response.object().hasActiveRide();
        } catch (RideServiceIntegrationException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Ride service active-ride check rejected for customerId={}: {} {}",
                    customerId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new RideServiceIntegrationException("Ride service rejected the active-ride check: " + summarize(e));
        } catch (Exception e) {
            log.error("Ride service active-ride check failed for customerId={}: {}", customerId, e.getMessage());
            throw new RideServiceIntegrationException("Unable to reach the ride service to check for an active ride.");
        }
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return (body != null && !body.isBlank()) ? body : e.getStatusText();
    }

    /** Raised on any Ride-service call failure — see this class's javadoc for the fail-closed handoff. */
    public static class RideServiceIntegrationException extends RuntimeException {
        public RideServiceIntegrationException(String message) {
            super(message);
        }
    }
}
