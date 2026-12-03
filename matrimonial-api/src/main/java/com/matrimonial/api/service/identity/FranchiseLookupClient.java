package com.matrimonial.api.service.identity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.FranchiseClientProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.List;

/**
 * Asks Rider_FranchiseService (which took the franchise feature over from Rider_UAM) to resolve a franchise code. Calls carry
 * the shared service token. Read-only, so a failed call is safe to repeat; an outage, a rejected call or an empty answer
 * surfaces as {@code DownstreamUnavailableException} and never as "not found".
 */
@Component
public class FranchiseLookupClient {

    private static final Logger log = LoggerFactory.getLogger(FranchiseLookupClient.class);

    /** The franchise service's answer for a code; {@code found} is true only for an existing, active franchise that offers this application. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FranchiseLookup(boolean found, String franchiseId, String code, List<String> applications) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FranchiseEnvelope(FranchiseLookup responseObject) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;
    private final UamAuthProperties uamAuth;

    public FranchiseLookupClient(FranchiseClientProperties properties, InternalServiceProperties internal,
                                 UamAuthProperties uamAuth, @LoadBalanced WebClient.Builder loadBalanced) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        boolean explicit = StringUtils.hasText(properties.getBaseUrl());
        String baseUrl = explicit ? properties.getBaseUrl() : properties.getDiscoveryUrl();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(FranchiseIdentityConstants.CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.serviceToken = internal.getServiceToken();
        this.uamAuth = uamAuth;
    }

    /** Looks a franchise code up for this application and the given organization. */
    public FranchiseLookup lookupFranchise(String code, String tenantId) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so the franchise service cannot be called");
        }
        String applicationCode = uamAuth.primaryApplicationCode();
        FranchiseEnvelope envelope;
        try {
            envelope = caller.callBlocking(() -> webClient.get()
                    .uri(uri -> {
                        var builder = uri.path(FranchiseIdentityConstants.BY_CODE_PATH)
                                .queryParam(FranchiseIdentityConstants.APPLICATION_PARAM, applicationCode);
                        if (StringUtils.hasText(tenantId)) {
                            builder.queryParam(FranchiseIdentityConstants.TENANT_PARAM, tenantId);
                        }
                        return builder.build(code);
                    })
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .retrieve().bodyToMono(FranchiseEnvelope.class), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            // The franchise service answered with an error (for example it rejected the service token): not a "not found".
            log.error("franchise.lookup.rejected path={} status={}", FranchiseIdentityConstants.BY_CODE_PATH, e.getStatusCode().value());
            throw new DownstreamUnavailableException(FranchiseIdentityConstants.CALLER, DownstreamUnavailableException.Reason.FAILED, e);
        }
        if (envelope == null || envelope.responseObject() == null) {
            throw new DownstreamUnavailableException(FranchiseIdentityConstants.CALLER, DownstreamUnavailableException.Reason.FAILED, null);
        }
        return envelope.responseObject();
    }
}
