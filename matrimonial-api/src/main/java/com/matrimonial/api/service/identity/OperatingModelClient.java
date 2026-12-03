package com.matrimonial.api.service.identity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.UamClientProperties;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import java.time.Duration;
import java.util.Optional;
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
 * Asks Rider_UAM which operating model (DIRECT or FRANCHISE) an organization runs today, with the shared service token. A read,
 * so safe to repeat. UAM answering 404 (it does not know the organization) means no model; any other error, and an outage,
 * surfaces as {@code DownstreamUnavailableException}. UAM never calls this service on that path, so there is no cycle.
 */
@Component
public class OperatingModelClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelOnDay(String organizationId, String date, String model) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(ModelOnDay responseObject) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;

    @Autowired
    public OperatingModelClient(UamClientProperties properties, InternalServiceProperties internal,
                                @LoadBalanced WebClient.Builder loadBalanced) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        // An explicit address wins and uses a plain builder; otherwise UAM is found by its Eureka name (as UamProvisioningClient).
        boolean explicit = StringUtils.hasText(properties.getBaseUrl());
        String baseUrl = explicit ? properties.getBaseUrl() : properties.getDiscoveryUrl();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(UamIdentityConstants.OPERATING_MODEL_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.serviceToken = internal.getServiceToken();
    }

    /** Package-private for tests: a ready client and caller. */
    OperatingModelClient(WebClient webClient, ResilientCaller caller, String serviceToken) {
        this.webClient = webClient;
        this.caller = caller;
        this.serviceToken = serviceToken;
    }

    /** The organization's model today; empty when UAM does not know the organization. */
    public Optional<String> modelOf(String tenantId) {
        try {
            Envelope envelope = caller.callBlocking(() -> webClient.get().uri(UamIdentityConstants.OPERATING_MODEL_PATH, tenantId)
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE);
            return Optional.ofNullable(envelope).map(Envelope::responseObject).map(ModelOnDay::model);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw new DownstreamUnavailableException(UamIdentityConstants.OPERATING_MODEL_CALLER, DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
