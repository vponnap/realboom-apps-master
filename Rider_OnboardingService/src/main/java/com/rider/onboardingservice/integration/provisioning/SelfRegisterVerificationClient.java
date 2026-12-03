package com.rider.onboardingservice.integration.provisioning;

import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.OutboundCallProfiles;

import lombok.extern.slf4j.Slf4j;

/**
 * Asks Rider_UAM to spend the email verification token an applicant earned by entering the emailed code, as this service's own
 * internal identity (shared service token). The call changes state (a token is single use), so it is never repeated: a timeout
 * counts as "not verified" and the applicant asks for a new code.
 */
@Component
@Slf4j
public class SelfRegisterVerificationClient {

    /** Relative to the UAM base URL. */
    static final String VERIFY_TOKEN_PATH = "/internal/self-register/verify-token";

    /** Relative to the UAM base URL. */
    static final String SEND_PASSWORD_CODE_PATH = "/internal/self-register/send-password-code";

    private final WebClient uamWebClient;
    private final String serviceToken;
    private final ResilientCaller uam = OutboundCallProfiles.uam();

    public SelfRegisterVerificationClient(@Qualifier("uamWebClient") WebClient uamWebClient,
                                          @Value("${rider.internal.service-token}") String serviceToken) {
        this.uamWebClient = uamWebClient;
        this.serviceToken = serviceToken;
    }

    /**
     * Asks Rider_UAM to email the new member the code they use to choose their own password. Best effort: a failure is logged and
     * never reaches the caller, because the member can always ask for the same code with "Forgot password".
     */
    public void sendSetPasswordCode(String email) {
        Map<String, Object> body = Map.of("requestObject", Map.of("email", email));
        try {
            uam.callBlocking(() -> uamWebClient.post()
                    .uri(SEND_PASSWORD_CODE_PATH)
                    .header(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.UNSAFE);
        } catch (RuntimeException e) {
            log.warn("The set-password code could not be requested from Rider_UAM: {}", e.getMessage());
        }
    }

    /** @return true exactly once for a token issued for this email and application that has not expired */
    public boolean spend(String email, String token, String applicationCode) {
        Map<String, Object> body = Map.of("requestObject", Map.of("email", email, "token", token, "applicationCode", applicationCode));
        try {
            JsonNode raw = uam.callBlocking(() -> uamWebClient.post()
                    .uri(VERIFY_TOKEN_PATH)
                    .header(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.UNSAFE);
            return raw != null && raw.path("success").asBoolean(false) && raw.path("responseObject").path("verified").asBoolean(false);
        } catch (WebClientResponseException e) {
            log.warn("Rider_UAM refused the verification-token check: {}", e.getStatusCode());
            return false;
        }
    }
}
