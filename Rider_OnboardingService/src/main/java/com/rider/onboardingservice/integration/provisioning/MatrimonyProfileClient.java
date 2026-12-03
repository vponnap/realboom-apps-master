package com.rider.onboardingservice.integration.provisioning;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates the matrimony profile of an approved MATRIMONY_MEMBER, as this service's own internal identity (the shared
 * service token on the WebClient), after the applicant's account exists in the identity service.
 *
 * Safe to repeat: the matrimony API answers 409 PROFILE_ALREADY_EXISTS for a user that already has one, which counts
 * as success here. A failure is a {@link ProfileCreationException} carrying the user id, so the retry skips
 * account creation and only creates the missing profile. The live selfie is already in document storage, so only its
 * document id is sent; the matrimony API takes it over as a verified photo of the profile.
 */
@Component
@Slf4j
public class MatrimonyProfileClient {

    private final WebClient matrimonyWebClient;
    private final ResilientCaller matrimony = OutboundCallProfiles.matrimonyService();

    public MatrimonyProfileClient(@Qualifier("matrimonyServiceWebClient") WebClient matrimonyWebClient) {
        this.matrimonyWebClient = matrimonyWebClient;
    }

    public void createProfile(String userId, Map<String, Object> answers) {
        Map<String, Object> body = requestBody(userId, answers);
        try {
            matrimony.callBlocking(() -> matrimonyWebClient.post()
                    .uri(ApplicationProvisioningConstants.MATRIMONY_PROFILE_PATH)
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            if (alreadyExists(e)) {
                return;
            }
            log.error("Matrimony profile creation rejected for userId={}: {} {}", userId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new ProfileCreationException(userId,
                    "Account was created but the matrimony profile was rejected: "
                            + ProfileRejectionMessages.detail(e.getResponseBodyAsString(), e.getStatusText()));
        } catch (Exception e) {
            log.error("Matrimony profile creation call failed for userId={}: {}", userId, e.getMessage());
            throw new ProfileCreationException(userId,
                    "Account was created but the matrimony service could not be reached to create the profile.");
        }
    }

    /** The body of the create-profile call: the account, the referral, the profile answers and the selfie's document id. */
    static Map<String, Object> requestBody(String userId, Map<String, Object> answers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        String referralCode = text(answers.get("referralCode"));
        if (referralCode != null) {
            body.put("referralCode", referralCode);
        }
        body.put("profile", profileFrom(answers));
        String selfie = text(answers.get(ApplicationProvisioningConstants.MATRIMONY_SELFIE_KEY));
        if (selfie != null) {
            body.put("photoDocumentIds", java.util.List.of(selfie));
        }
        return body;
    }

    /** Only the answers the matrimony profile knows, with whole numbers sent as numbers; blank answers are left out. */
    static Map<String, Object> profileFrom(Map<String, Object> answers) {
        Map<String, Object> profile = new LinkedHashMap<>();
        for (String key : ApplicationProvisioningConstants.MATRIMONY_PROFILE_TEXT_KEYS) {
            String value = text(answers.get(key));
            if (value != null) {
                profile.put(key, value);
            }
        }
        for (String key : ApplicationProvisioningConstants.MATRIMONY_PROFILE_NUMBER_KEYS) {
            Long value = wholeNumber(answers.get(key));
            if (value != null) {
                profile.put(key, value);
            }
        }
        return profile;
    }

    private static String text(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static Long wholeNumber(Object value) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        try {
            return new java.math.BigDecimal(text).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }

    private static boolean alreadyExists(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return body != null && body.contains(ApplicationProvisioningConstants.PROFILE_ALREADY_EXISTS_CODE);
    }
}
