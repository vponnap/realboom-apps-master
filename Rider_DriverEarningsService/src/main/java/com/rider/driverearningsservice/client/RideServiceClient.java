package com.rider.driverearningsservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.client.dto.RideHistoryPage;
import com.rider.driverearningsservice.client.dto.RideServiceApiResponse;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;

/**
 * HTTP client for Rider_RideService's {@code GET /rides/history?driverId=} — the source of
 * truth for a driver's fare/ride data. This service deliberately owns no ride ledger of its
 * own; earnings/trips-today/performance are all computed live from this call.
 *
 * Capped at one page of {@link #HISTORY_PAGE_SIZE} rides (most-recent-first, same
 * bounded-history precedent as the monolith's own findTop100/findTop50 queries) rather than
 * paging through a driver's entire lifetime history.
 *
 * Requires a valid bearer JWT (RideController has no permitAll matcher for /rides/history).
 * Forwards the caller's own Authorization header rather than minting a service identity,
 * same choice as Rider_CustomerService's RideServiceClient/PaymentServiceClient.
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

    public List<RideSummary> getDriverRideHistory(String driverId, String authorizationHeader) {
        try {
            RideServiceApiResponse<RideHistoryPage> response = caller.callBlocking(() -> webClient.get()
                    .uri(uriBuilder -> uriBuilder.path(ClientConstants.RIDE_HISTORY_PATH)
                            .queryParam("driverId", driverId)
                            .queryParam("page", ClientConstants.RIDE_HISTORY_FIRST_PAGE)
                            .queryParam("size", ClientConstants.RIDE_HISTORY_PAGE_SIZE)
                            .build())
                    .headers(headers -> applyAuthHeader(headers, authorizationHeader))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<RideServiceApiResponse<RideHistoryPage>>() {}),
                    Idempotency.SAFE);
            if (response == null || response.object() == null) {
                throw new UpstreamServiceException("Ride service returned an empty response for driverId=" + driverId);
            }
            return response.object().content() != null ? response.object().content() : List.of();
        } catch (UpstreamServiceException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Ride service history lookup rejected for driverId={}: {} {}",
                    driverId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new UpstreamServiceException("Ride service rejected the ride-history lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("Ride service history lookup failed for driverId={}: {}", driverId, e.getMessage());
            throw new UpstreamServiceException("Unable to reach the ride service to look up ride history.");
        }
    }

    private void applyAuthHeader(HttpHeaders headers, String authorizationHeader) {
        if (StringUtils.hasText(authorizationHeader)) {
            headers.set(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return (body != null && !body.isBlank()) ? body : e.getStatusText();
    }
}
