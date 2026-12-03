package com.rider.dispatchservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.FranchiseEnvelope;
import com.rider.dispatchservice.client.dto.FranchiseSubscriptionStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * HTTP client for Rider_FranchiseService, which owns driver subscriptions. Dispatch asks it only whether a driver may go online.
 * The call is a read, so it is SAFE (retried on a transient failure) through a {@link ResilientCaller}, with the service token;
 * the organization is a required query parameter.
 * <p>
 * Contract: {@code GET {FRANCHISE_SERVICE_URL}/api/v1/franchise/internal/drivers/{userId}/subscription-status?tenantId=..}
 * answering {@code {success, responseObject: {required, active, validUntil, blockedReason}}}.
 */
@Component
@Slf4j
public class FranchiseServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public FranchiseServiceClient(@Qualifier("franchiseServiceWebClient") WebClient webClient,
                                  @Qualifier("franchiseResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * The driver's subscription status in their organization.
     *
     * @throws DownstreamUnavailableException when Franchise could not answer, or answered something Dispatch cannot use
     */
    public FranchiseSubscriptionStatus subscriptionStatus(String driverId, String tenantId) {
        try {
            FranchiseEnvelope<FranchiseSubscriptionStatus> envelope = caller.callBlocking(() -> webClient.get()
                            .uri(uri -> uri.path(ClientConstants.FRANCHISE_SUBSCRIPTION_STATUS_PATH)
                                    .queryParam(ClientConstants.FRANCHISE_TENANT_PARAM, tenantId)
                                    .build(driverId))
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<FranchiseEnvelope<FranchiseSubscriptionStatus>>() {}),
                    Idempotency.SAFE);
            if (envelope == null || envelope.responseObject() == null) {
                throw new DownstreamUnavailableException(ClientConstants.FRANCHISE_DOWNSTREAM,
                        DownstreamUnavailableException.Reason.FAILED, null);
            }
            return envelope.responseObject();
        } catch (WebClientResponseException e) {
            log.warn("Franchise service rejected the subscription status of driver {}: {}", driverId, e.getStatusCode());
            throw new DownstreamUnavailableException(ClientConstants.FRANCHISE_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
