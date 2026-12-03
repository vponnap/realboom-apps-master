package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Asks Rider_UAM to find or create the applicant's account and grant it access to an application, as this
 * service's own internal identity (shared service token), never as the applicant.
 *
 * Unlike {@link UserProvisioningClient#registerUamUser}, this call is safe to repeat: UAM looks the person up by
 * mobile/email first, so a retry returns the same account rather than creating a second one.
 */
@Component
@Slf4j
public class ApplicationAccessProvisioningClient {

    /**
     * @param created           true when UAM created the account, false when the person already had one
     * @param temporaryPassword the one-time password UAM set on an account it created (null for an existing account);
     *                          to be passed on to the member once and never stored or logged
     */
    public record ProvisionedUser(String userId, boolean created, String temporaryPassword) {
        public ProvisionedUser(String userId, boolean created) {
            this(userId, created, null);
        }

        // Never print the password, wherever this record ends up in a log line or an exception message.
        @Override
        public String toString() {
            return "ProvisionedUser[userId=" + userId + ", created=" + created + "]";
        }
    }

    private final WebClient uamWebClient;
    private final String serviceToken;
    private final ResilientCaller uam = OutboundCallProfiles.uam();

    public ApplicationAccessProvisioningClient(@Qualifier("uamWebClient") WebClient uamWebClient,
                                               @Value("${rider.internal.service-token}") String serviceToken) {
        this.uamWebClient = uamWebClient;
        this.serviceToken = serviceToken;
    }

    /** Provisions the person with no organization named: UAM puts the account in its own organization or the default one. */
    public ProvisionedUser provisionUser(String name, String mobile, String email, String userType, String applicationCode) {
        return provisionUser(name, mobile, email, userType, applicationCode, null);
    }

    /**
     * @param tenantId the organization the submission belongs to; when set, UAM makes the person an active member of that
     *                 organization (refusing an unknown, inactive or unsubscribed one). Null or blank sends no organization,
     *                 so UAM keeps its default. Sent in the body because this is a trusted service-to-service call.
     */
    public ProvisionedUser provisionUser(String name, String mobile, String email, String userType, String applicationCode,
                                         String tenantId) {
        Map<String, Object> requestObject = new LinkedHashMap<>();
        requestObject.put("name", name);
        requestObject.put("mobile", mobile);
        requestObject.put("email", email);
        requestObject.put("userType", userType);
        requestObject.put("applicationCode", applicationCode);
        if (tenantId != null && !tenantId.isBlank()) {
            requestObject.put(ApplicationProvisioningConstants.TENANT_ID_FIELD, tenantId.trim());
        }
        Map<String, Object> body = Map.of("requestObject", requestObject);

        try {
            JsonNode raw = uam.callBlocking(() -> uamWebClient.post()
                    .uri(ApplicationProvisioningConstants.PROVISION_USER_PATH)
                    .header(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            if (raw == null || !raw.path("success").asBoolean(false)) {
                String message = raw != null ? raw.path("message").asText("unknown error") : "empty response";
                throw new ProvisioningException("Rider_UAM could not provision the account: " + message);
            }
            JsonNode result = raw.path("responseObject");
            String userId = result.path("userId").asText(null);
            if (userId == null || userId.isBlank()) {
                throw new ProvisioningException("Rider_UAM response did not include a userId.");
            }
            return new ProvisionedUser(userId, result.path("created").asBoolean(false), result.path("temporaryPassword").asText(null));
        } catch (ProvisioningException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_UAM provision-user rejected for mobile={}: {} {}", mobile, e.getStatusCode(), e.getResponseBodyAsString());
            throw new ProvisioningException("Rider_UAM rejected the account: " + describe(e));
        } catch (Exception e) {
            log.error("Rider_UAM provision-user call failed for mobile={}: {}", mobile, e.getMessage());
            throw new ProvisioningException("Unable to reach Rider_UAM to provision the account.", e);
        }
    }

    /** Reads UAM's own error text (validation detail or message) so the reviewer sees why, not just the status. */
    private String describe(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        if (body == null || body.isBlank()) {
            return e.getStatusText();
        }
        try {
            JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
            JsonNode details = root.path("responseObject");
            if (details.isArray() && !details.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (JsonNode detail : details) {
                    if (sb.length() > 0) {
                        sb.append("; ");
                    }
                    String field = detail.path("field").asText("");
                    String message = detail.path("message").asText("");
                    sb.append(field.isBlank() ? message : field + ": " + message);
                }
                return sb.toString();
            }
            String message = root.path("message").asText("");
            return message.isBlank() ? body : message;
        } catch (Exception ignored) {
            return body;
        }
    }
}
