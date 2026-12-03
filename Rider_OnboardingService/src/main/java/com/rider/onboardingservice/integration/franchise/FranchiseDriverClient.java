package com.rider.onboardingservice.integration.franchise;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.IntegrationConstants;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Rider_FranchiseService's internal driver endpoints: the franchises a driver may join in an organization, one such
 * franchise, and the driver's membership of it. Made with this service's own service token (a default header of the
 * {@code franchiseServiceWebClient}) through the resilient caller; every call is idempotent, so all are SAFE to repeat.
 *
 * <p>A Franchise that cannot answer is a {@link DownstreamUnavailableException} for the reads (a 503 to the applicant,
 * never "no franchise"), and a {@link ProfileCreationException} carrying the driver's user id for the membership, so an
 * approval keeps the account and a retry repeats only what is missing.
 */
@Component
@Slf4j
public class FranchiseDriverClient {

    private final WebClient franchiseWebClient;
    private final ResilientCaller franchise = OutboundCallProfiles.franchise();

    public FranchiseDriverClient(@Qualifier("franchiseServiceWebClient") WebClient franchiseWebClient) {
        this.franchiseWebClient = franchiseWebClient;
    }

    /** The active franchises of the organization that have the driver application, in Franchise's order. */
    public List<FranchiseOption> driverFranchiseOptions(String tenantId) {
        JsonNode raw = read(() -> franchiseWebClient.get()
                .uri(builder -> builder.path(FranchiseClientConstants.FRANCHISE_OPTIONS_PATH)
                        .queryParam(FranchiseClientConstants.PARAM_TENANT_ID, tenantId).build())
                .retrieve()
                .bodyToMono(JsonNode.class));
        List<FranchiseOption> options = new ArrayList<>();
        for (JsonNode item : raw.path(FranchiseClientConstants.FIELD_RESPONSE_OBJECT)) {
            String id = text(item, FranchiseClientConstants.FIELD_FRANCHISE_ID);
            if (id != null) {
                options.add(new FranchiseOption(id, text(item, FranchiseClientConstants.FIELD_CODE),
                        text(item, FranchiseClientConstants.FIELD_NAME), text(item, FranchiseClientConstants.FIELD_CITY_ID),
                        text(item, FranchiseClientConstants.FIELD_CITY_NAME)));
            }
        }
        return options;
    }

    /**
     * The franchise, when it is an active franchise of the organization with the driver application; empty when Franchise
     * says it is not (found=false, or 404).
     */
    public Optional<DriverFranchise> driverFranchise(String tenantId, String franchiseId) {
        JsonNode raw;
        try {
            raw = read(() -> franchiseWebClient.get()
                    .uri(builder -> builder.path(FranchiseClientConstants.DRIVER_FRANCHISE_PATH)
                            .queryParam(FranchiseClientConstants.PARAM_TENANT_ID, tenantId).build(franchiseId))
                    .retrieve()
                    .bodyToMono(JsonNode.class));
        } catch (WebClientResponseException.NotFound notFound) {
            return Optional.empty();
        }
        JsonNode result = raw.path(FranchiseClientConstants.FIELD_RESPONSE_OBJECT);
        String id = text(result, FranchiseClientConstants.FIELD_FRANCHISE_ID);
        if (!result.path(FranchiseClientConstants.FIELD_FOUND).asBoolean(false) || id == null) {
            return Optional.empty();
        }
        return Optional.of(new DriverFranchise(id, text(result, FranchiseClientConstants.FIELD_CODE),
                text(result, FranchiseClientConstants.FIELD_NAME), text(result, FranchiseClientConstants.FIELD_OWNER_USER_ID)));
    }

    /**
     * Makes the driver a DRIVER member of the franchise in the organization. Idempotent at Franchise (the same user and
     * franchise answer the existing membership), so it is retried on transient failures and repeated by a retry of the
     * approval. Every failure is a {@link ProfileCreationException} carrying {@code userId}.
     */
    public DriverMembership addDriverMembership(String tenantId, String userId, String franchiseId,
                                                String name, String phone, String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FranchiseClientConstants.FIELD_USER_ID, userId);
        body.put(FranchiseClientConstants.FIELD_FRANCHISE_ID, franchiseId);
        body.put(FranchiseClientConstants.FIELD_NAME, name);
        body.put(FranchiseClientConstants.FIELD_PHONE, phone);
        body.put(FranchiseClientConstants.FIELD_EMAIL, email);
        try {
            JsonNode raw = franchise.callBlocking(() -> franchiseWebClient.post()
                    .uri(FranchiseClientConstants.DRIVER_MEMBERSHIPS_PATH)
                    .header(FranchiseClientConstants.TENANT_HEADER, tenantId)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            if (raw == null || !raw.path(FranchiseClientConstants.FIELD_SUCCESS).asBoolean(false)) {
                throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE);
            }
            JsonNode result = raw.path(FranchiseClientConstants.FIELD_RESPONSE_OBJECT);
            return new DriverMembership(text(result, FranchiseClientConstants.FIELD_MEMBER_ID),
                    text(result, FranchiseClientConstants.FIELD_FRANCHISE_ID), text(result, FranchiseClientConstants.FIELD_USER_ID),
                    result.path(FranchiseClientConstants.FIELD_CREATED).asBoolean(false));
        } catch (ProfileCreationException e) {
            throw e;
        } catch (WebClientResponseException e) {
            int status = e.getStatusCode().value();
            log.error("Rider_FranchiseService refused the driver membership of userId={} in franchise {}: {}",
                    userId, franchiseId, status);
            if (status == HttpStatus.CONFLICT.value()) {
                throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_OTHER_FRANCHISE);
            }
            if (status == HttpStatus.BAD_REQUEST.value() || status == HttpStatus.NOT_FOUND.value()) {
                throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_FRANCHISE_UNAVAILABLE);
            }
            throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE);
        } catch (RuntimeException e) {
            log.error("Rider_FranchiseService driver membership call failed for userId={}: {}", userId, e.getMessage());
            throw new ProfileCreationException(userId, FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE);
        }
    }

    /**
     * A read made through the resilient caller. A 404 is rethrown for the caller to read as "not there"; any other 4xx
     * (wrong service token, a refused request) and an unsuccessful envelope are a platform fault, not an empty answer.
     */
    private JsonNode read(java.util.function.Supplier<reactor.core.publisher.Mono<JsonNode>> call) {
        try {
            JsonNode raw = franchise.callBlocking(call, Idempotency.SAFE);
            if (raw == null || !raw.path(FranchiseClientConstants.FIELD_SUCCESS).asBoolean(false)) {
                throw new DownstreamUnavailableException(IntegrationConstants.CALLER_FRANCHISE,
                        DownstreamUnavailableException.Reason.FAILED, null);
            }
            return raw;
        } catch (WebClientResponseException.NotFound notFound) {
            throw notFound;
        } catch (WebClientResponseException e) {
            throw new DownstreamUnavailableException(IntegrationConstants.CALLER_FRANCHISE,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }
}
