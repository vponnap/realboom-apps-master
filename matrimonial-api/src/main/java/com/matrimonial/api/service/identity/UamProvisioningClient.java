package com.matrimonial.api.service.identity;

import com.matrimonial.api.util.ServiceCallConstants;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.config.UamClientProperties;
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
import java.util.Map;

/**
 * Asks Rider_UAM to find or create the account of a person and give it access to this application, so that accounts
 * (and their sign-in) always belong to UAM. Calls carry the shared service token. UAM answers the same way every time
 * for the same person, so a failed call is safe to repeat; an outage surfaces as {@code DownstreamUnavailableException}.
 */
@Component
public class UamProvisioningClient {

    private static final Logger log = LoggerFactory.getLogger(UamProvisioningClient.class);

    /** The account UAM found or created. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProvisionedUser(String userId, boolean created, String temporaryPassword) {

        public ProvisionedUser(String userId, boolean created) {
            this(userId, created, null);
        }

        /** Never prints the password: this record can end up in a log line. */
        @Override
        public String toString() {
            return "ProvisionedUser[userId=" + userId + ", created=" + created + "]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(ProvisionedUser responseObject) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;
    private final UamAuthProperties uamAuth;
    private final String baseUrl;

    public UamProvisioningClient(UamClientProperties properties, InternalServiceProperties internal,
                                 UamAuthProperties uamAuth, @LoadBalanced WebClient.Builder loadBalanced) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        // An explicit address wins and uses a plain builder; otherwise UAM is found by its Eureka name.
        boolean explicit = StringUtils.hasText(properties.getBaseUrl());
        this.baseUrl = explicit ? properties.getBaseUrl() : properties.getDiscoveryUrl();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(UamIdentityConstants.PROVISIONING_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.serviceToken = internal.getServiceToken();
        this.uamAuth = uamAuth;
    }

    /**
     * The customer account for this person, created when UAM has none, with access to this application. UAM looks the
     * person up by mobile and email, so repeating the call (or adding someone who already has an account) is safe.
     */
    public ProvisionedUser provisionCustomer(String name, String mobile, String email) {
        return provisionCustomer(name, mobile, email, null);
    }

    /**
     * Same, and when {@code tenantId} is given (the adding staff member's organization) the person is made a member of it:
     * one account per person, belonging to several organizations.
     */
    public ProvisionedUser provisionCustomer(String name, String mobile, String email, String tenantId) {
        return provisionCustomer(name, mobile, email, tenantId, null);
    }

    /** As above, granting access to {@code requestedApplicationCode} when this API accepts it (see UamAuthProperties#resolveApplicationCode). */
    public ProvisionedUser provisionCustomer(String name, String mobile, String email, String tenantId, String requestedApplicationCode) {
        String applicationCode = uamAuth.resolveApplicationCode(requestedApplicationCode);
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so UAM cannot be called");
        }
        Map<String, Object> request = new java.util.LinkedHashMap<>(Map.of("name", name, "mobile", mobile, "email", email,
                "userType", UamIdentityConstants.CUSTOMER_USER_TYPE, "applicationCode", applicationCode));
        if (StringUtils.hasText(tenantId)) {
            request.put("tenantId", tenantId);
        }
        Map<String, Object> body = Map.of(
                "requestObject", request,
                "doesInputHaveEncryptedData", false, "success", false, "pageNo", 0, "pageSize", 0, "useOrOperator", false);
        Envelope envelope;
        try {
            envelope = caller.callBlocking(() -> webClient.post().uri(UamIdentityConstants.PROVISION_PATH)
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .bodyValue(body)
                    .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE);
        } catch (DownstreamUnavailableException e) {
            // The exception only says FAILED; the cause tells a wrong address from a rejected token or a UAM error.
            log.error("uam.provision.failed baseUrl={} path={} reason={} cause={}", baseUrl, UamIdentityConstants.PROVISION_PATH, e.reason(),
                    describe(e.getCause()));
            throw e;
        } catch (org.springframework.web.reactive.function.client.WebClientResponseException e) {
            // UAM answered with an error: 404 here means the application code is not registered in UAM (check UAM_APPLICATION_CODE).
            log.error("uam.provision.rejected path={} status={} applicationCode={} body={}", UamIdentityConstants.PROVISION_PATH, e.getStatusCode().value(),
                    applicationCode, e.getResponseBodyAsString().length() > 300 ? e.getResponseBodyAsString().substring(0, 300) : e.getResponseBodyAsString());
            throw e;
        }
        if (envelope == null || envelope.responseObject() == null || !StringUtils.hasText(envelope.responseObject().userId())) {
            throw new IllegalStateException("The identity service did not return an account for this customer");
        }
        return envelope.responseObject();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PasswordIssued(String userId, String temporaryPassword) {

        /** Never prints the password: this record can end up in a log line. */
        @Override
        public String toString() {
            return "PasswordIssued[userId=" + userId + "]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PasswordEnvelope(PasswordIssued responseObject) {
    }

    /**
     * A one-time password for an active customer account that has none yet (it signed up with a one-time code), so the activation
     * email can carry sign-in details. Empty when the account already has a password (it is left as it is). Not retried: a repeat
     * would find the password just set and answer with nothing, losing it.
     */
    public java.util.Optional<String> issueTemporaryPassword(String userId) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so UAM cannot be called");
        }
        Map<String, Object> body = Map.of(
                "requestObject", Map.of("userId", userId),
                "doesInputHaveEncryptedData", false, "success", false, "pageNo", 0, "pageSize", 0, "useOrOperator", false);
        PasswordEnvelope envelope = caller.callBlocking(() -> webClient.post().uri(UamIdentityConstants.ISSUE_PASSWORD_PATH)
                .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .bodyValue(body)
                .retrieve().bodyToMono(PasswordEnvelope.class), Idempotency.UNSAFE);
        return envelope == null || envelope.responseObject() == null
                ? java.util.Optional.empty()
                : java.util.Optional.ofNullable(envelope.responseObject().temporaryPassword()).filter(StringUtils::hasText);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TenantsEnvelope(Map<String, String> responseObject) {
    }

    /**
     * The organization UAM records for each of the given accounts (an account with none, or unknown to UAM, is left out). Read-only,
     * so a failed call is safe to repeat.
     */
    public Map<String, String> tenantsOf(java.util.Collection<String> userIds) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so UAM cannot be called");
        }
        String ids = String.join(",", userIds);
        TenantsEnvelope envelope = caller.callBlocking(() -> webClient.get()
                .uri(uri -> uri.path(UamIdentityConstants.TENANTS_PATH).queryParam(UamIdentityConstants.TENANTS_IDS_PARAM, ids).build())
                .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .retrieve().bodyToMono(TenantsEnvelope.class), Idempotency.SAFE);
        return envelope == null || envelope.responseObject() == null ? Map.of() : envelope.responseObject();
    }

    /** What went wrong, without secrets: the HTTP status when UAM answered, otherwise the exception and its message. */
    static String describe(Throwable cause) {
        if (cause instanceof WebClientResponseException http) {
            return "HTTP " + http.getStatusCode().value() + (http.getStatusCode().value() == 401 || http.getStatusCode().value() == 403
                    ? " (UAM rejected the service token: RIDER_INTERNAL_SERVICE_TOKEN must equal UAM's)" : "");
        }
        return cause == null ? "unknown" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }
}
