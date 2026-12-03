package com.matrimonial.api.service.franchise;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.matrimonial.api.config.FranchiseClientProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

/**
 * Tells Rider_FranchiseService who brought a customer in ({@code PUT /internal/attributions}, service token, organization in
 * {@code X-Tenant-Id}). The franchise service owns attribution (docs/FRANCHISE_PLAN.md, step 6) and fills only what is still empty,
 * so the PUT is idempotent and retried. A 400 (for example a franchise it does not know) is a refusal the caller logs; any other
 * error and an outage surface as {@code DownstreamUnavailableException}. The franchise service never calls this API on that path.
 */
@Component
public class FranchiseAttributionClient {

    /** The attribution as the franchise service takes it. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Attribution(String applicationCode, String customerUserId, String franchiseId, String agentUserId,
                              String referrerUserId, String source) {
    }

    /** What the franchise service did with it. */
    public enum Outcome { RECORDED, REFUSED }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;

    @Autowired
    public FranchiseAttributionClient(FranchiseClientProperties properties, InternalServiceProperties internal,
                                      @LoadBalanced WebClient.Builder loadBalanced) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        boolean explicit = StringUtils.hasText(properties.getBaseUrl());
        String baseUrl = explicit ? properties.getBaseUrl() : properties.getDiscoveryUrl();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(FranchiseMatrimonyConstants.ATTRIBUTION_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.serviceToken = internal.getServiceToken();
    }

    /** Package-private for tests: a ready client and caller. */
    FranchiseAttributionClient(WebClient webClient, ResilientCaller caller, String serviceToken) {
        this.webClient = webClient;
        this.caller = caller;
        this.serviceToken = serviceToken;
    }

    /**
     * Records the attribution for the organization.
     *
     * @throws DownstreamUnavailableException when the franchise service cannot be reached or fails
     */
    public Outcome put(String tenantId, Attribution attribution) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so the franchise service cannot be called");
        }
        try {
            // An idempotent PUT: the franchise service only fills empty fields, so a retry after a timeout changes nothing.
            caller.callBlocking(() -> webClient.put()
                    .uri(FranchiseMatrimonyConstants.ATTRIBUTIONS_PATH)
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .header(ServiceCallConstants.TENANT_HEADER, tenantId)
                    .bodyValue(attribution)
                    .retrieve().toBodilessEntity(), Idempotency.SAFE);
            return Outcome.RECORDED;
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.BAD_REQUEST.value()) {
                return Outcome.REFUSED;
            }
            throw new DownstreamUnavailableException(FranchiseMatrimonyConstants.ATTRIBUTION_CALLER, DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
