package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.IntegrationConstants;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Reads, from Rider_UAM, which organizations an applicant may be onboarded into for an application. Idempotent GETs made
 * through the resilient caller (retry, breaker, correlation id forwarded by the WebClient filter) with this service's
 * own service token. A UAM that cannot answer surfaces as {@link DownstreamUnavailableException}, never as "no organization".
 */
@Component
public class SelfSignupOrganizationClient {

    /** An eligible organization: the id to stamp on the submission, plus its code and display name. */
    public record EligibleOrganization(String organizationId, String code, String name) {
    }

    private final WebClient uamWebClient;
    private final String serviceToken;
    private final ResilientCaller uam = OutboundCallProfiles.uam();

    public SelfSignupOrganizationClient(@Qualifier("uamWebClient") WebClient uamWebClient,
                                        @Value("${rider.internal.service-token}") String serviceToken) {
        this.uamWebClient = uamWebClient;
        this.serviceToken = serviceToken;
    }

    /** The organizations eligible for the application, in UAM's order (by name). */
    public List<EligibleOrganization> eligible(String applicationCode) {
        JsonNode raw = get(builder -> builder.path(SelfSignupOrganizationConstants.ELIGIBLE_PATH)
                .queryParam(SelfSignupOrganizationConstants.PARAM_APPLICATION_CODE, applicationCode).build());
        List<EligibleOrganization> out = new ArrayList<>();
        for (JsonNode item : raw.path("responseObject")) {
            out.add(toOrganization(item));
        }
        return out;
    }

    /** The eligible organization with that code, or empty when UAM says it is unknown or not eligible (404). */
    public Optional<EligibleOrganization> resolve(String applicationCode, String organizationCode) {
        try {
            JsonNode raw = get(builder -> builder.path(SelfSignupOrganizationConstants.RESOLVE_PATH)
                    .queryParam(SelfSignupOrganizationConstants.PARAM_APPLICATION_CODE, applicationCode)
                    .queryParam(SelfSignupOrganizationConstants.PARAM_ORGANIZATION_CODE, organizationCode).build());
            return Optional.of(toOrganization(raw.path("responseObject")));
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            // 401 (wrong service token) or another unexpected answer: a platform fault, not the applicant's mistake.
            throw new DownstreamUnavailableException(IntegrationConstants.CALLER_UAM, DownstreamUnavailableException.Reason.FAILED, e);
        }
    }

    private JsonNode get(java.util.function.Function<org.springframework.web.util.UriBuilder, java.net.URI> uri) {
        try {
            JsonNode raw = uam.callBlocking(() -> uamWebClient.get()
                    .uri(uri)
                    .header(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            if (raw == null || !raw.path("success").asBoolean(false)) {
                throw new DownstreamUnavailableException(IntegrationConstants.CALLER_UAM, DownstreamUnavailableException.Reason.FAILED, null);
            }
            return raw;
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value() || !e.getStatusCode().is4xxClientError()) {
                throw e;
            }
            throw new DownstreamUnavailableException(IntegrationConstants.CALLER_UAM, DownstreamUnavailableException.Reason.FAILED, e);
        }
    }

    private static EligibleOrganization toOrganization(JsonNode node) {
        String id = node.path("organizationId").asText(null);
        if (id == null || id.isBlank()) {
            throw new DownstreamUnavailableException(IntegrationConstants.CALLER_UAM, DownstreamUnavailableException.Reason.FAILED, null);
        }
        return new EligibleOrganization(id, node.path("code").asText(null), node.path("name").asText(null));
    }
}
