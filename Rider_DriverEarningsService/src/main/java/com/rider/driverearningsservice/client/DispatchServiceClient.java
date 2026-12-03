package com.rider.driverearningsservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.client.dto.DispatchServiceApiResponse;
import com.rider.driverearningsservice.client.dto.DriverAcceptanceRate;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * HTTP client for Rider_DispatchService's existing {@code GET /drivers/{driverId}/acceptance-rate}
 * — a Redis-backed exponential moving average Dispatch already maintains for its own ranking
 * (see DriverAcceptanceRateService there), reused here for the performance dashboard's
 * acceptanceRate field rather than this service re-deriving a ratio from raw accept/decline/
 * expiry counts nothing currently exposes over HTTP. That endpoint sits under
 * Dispatch's own {@code /api/v1/dispatch/drivers/**}, which is currently permitAll() at its
 * SecurityConfig layer (network-level trust — see that service's own SecurityConfig
 * javadoc), so no auth header is sent here.
 */
@Component
@Slf4j
public class DispatchServiceClient {

    private final WebClient webClient;

    private final ResilientCaller caller;

    public DispatchServiceClient(@Qualifier("dispatchServiceWebClient") WebClient webClient,
                                 @Qualifier("dispatchResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    public double getAcceptanceRate(String driverId) {
        try {
            DispatchServiceApiResponse<DriverAcceptanceRate> response = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.DRIVER_ACCEPTANCE_RATE_PATH, driverId)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DispatchServiceApiResponse<DriverAcceptanceRate>>() {}),
                    Idempotency.SAFE);
            if (response == null || response.object() == null) {
                throw new UpstreamServiceException("Dispatch service returned an empty response for driverId=" + driverId);
            }
            return response.object().acceptanceRate();
        } catch (UpstreamServiceException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Dispatch service acceptance-rate lookup rejected for driverId={}: {} {}",
                    driverId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new UpstreamServiceException("Dispatch service rejected the acceptance-rate lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("Dispatch service acceptance-rate lookup failed for driverId={}: {}", driverId, e.getMessage());
            throw new UpstreamServiceException("Unable to reach the dispatch service to look up the acceptance rate.");
        }
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return (body != null && !body.isBlank()) ? body : e.getStatusText();
    }
}
