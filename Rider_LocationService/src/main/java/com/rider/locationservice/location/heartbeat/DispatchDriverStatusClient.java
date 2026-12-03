package com.rider.locationservice.location.heartbeat;

import com.rider.locationservice.location.LocationConstants;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * HTTP client for Dispatch's internal stale-driver endpoint
 * {@code POST /api/v1/internal/drivers/{driverId}/stale-offline} (service-token protected).
 * The call is idempotent (marking an AVAILABLE driver OFFLINE twice is the same as once), so it is
 * {@link Idempotency#SAFE} and retried on transient failure inside a {@link ResilientCaller}.
 */
@Component
@Slf4j
public class DispatchDriverStatusClient implements DriverStatusGateway {

    private final WebClient webClient;
    private final ResilientCaller caller;

    /** Creates the client on the shared Dispatch WebClient. */
    public DispatchDriverStatusClient(@Qualifier("dispatchWebClient") WebClient webClient,
                                      @Qualifier("dispatchResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    @Override
    public StaleDriverOutcome markOfflineIfAvailable(String driverId) {
        try {
            StaleDriverResponse response = caller.callBlocking(() -> webClient.post()
                            .uri(LocationConstants.DISPATCH_STALE_OFFLINE_PATH, driverId)
                            .retrieve()
                            .bodyToMono(StaleDriverResponse.class),
                    Idempotency.SAFE);
            return response != null && response.outcome() != null ? response.outcome() : StaleDriverOutcome.UNAVAILABLE;
        } catch (WebClientResponseException e) {
            // 4xx: Dispatch answered but refused this driver; leave the driver untouched.
            log.warn("Dispatch rejected stale-offline for driver {} (status {})", driverId, e.getStatusCode().value());
            return StaleDriverOutcome.UNAVAILABLE;
        }
        // DownstreamUnavailableException (timeout / failure / open breaker / overload) propagates on purpose:
        // the sweeper uses it to stop the cycle early rather than hammering Dispatch once per stale driver.
    }

    /** Wire shape of Dispatch's response. */
    record StaleDriverResponse(String driverId, StaleDriverOutcome outcome) {
    }
}
