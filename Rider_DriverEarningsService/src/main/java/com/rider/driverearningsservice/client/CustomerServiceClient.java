package com.rider.driverearningsservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.client.dto.DriverRatingSummary;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * HTTP client for Rider_CustomerService's {@code GET /drivers/{driverId}/ratings/summary} —
 * real average rating + count for a driver, used by the performance endpoint instead of the
 * monolith's hardcoded {@code averageRating = 4.0} bug in its incentive calculation (see
 * IncentiveEligibilityService for where this same fix applies there too).
 *
 * Returns a plain {@link DriverRatingSummary}, no {status,object} envelope — matches
 * Rider_CustomerService's own no-envelope convention. Requires a valid bearer JWT; forwards
 * the caller's own Authorization header, same choice as every other cross-service client on
 * this platform.
 */
@Component
@Slf4j
public class CustomerServiceClient {

    private final WebClient webClient;

    private final ResilientCaller caller;

    public CustomerServiceClient(@Qualifier("customerServiceWebClient") WebClient webClient,
                                 @Qualifier("customerResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    public DriverRatingSummary getDriverRatingSummary(String driverId, String authorizationHeader) {
        try {
            DriverRatingSummary response = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.DRIVER_RATING_SUMMARY_PATH, driverId)
                    .headers(headers -> applyAuthHeader(headers, authorizationHeader))
                    .retrieve()
                    .bodyToMono(DriverRatingSummary.class), Idempotency.SAFE);
            if (response == null) {
                throw new UpstreamServiceException("Customer service returned an empty response for driverId=" + driverId);
            }
            return response;
        } catch (UpstreamServiceException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Customer service rating-summary lookup rejected for driverId={}: {} {}",
                    driverId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new UpstreamServiceException("Customer service rejected the rating-summary lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("Customer service rating-summary lookup failed for driverId={}: {}", driverId, e.getMessage());
            throw new UpstreamServiceException("Unable to reach the customer service to look up the rating summary.");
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
