package com.rider.onboardingservice.integration.provisioning;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Turns the matrimony API's validation answer ({@code {"errorCode":"VALIDATION_ERROR","fieldErrors":{"profile.dateOfBirth":"Date of
 * birth must be in the past"}}}) into the readable sentence the admin and the applicant see, instead of a bare "Bad Request".
 * Pure: no I/O.
 */
final class ProfileRejectionMessages {

    /** The longest detail kept, so it always fits the submission's rejection reason. */
    static final int MAX_DETAIL_LENGTH = 400;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ProfileRejectionMessages() {
    }

    /**
     * @param responseBody the body of the 400 answer, may be null or not JSON
     * @param fallback     what to say when the body names no field problem
     * @return the field messages joined with "; ", or the fallback
     */
    static String detail(String responseBody, String fallback) {
        if (responseBody == null || responseBody.isBlank()) {
            return fallback;
        }
        try {
            JsonNode fields = MAPPER.readTree(responseBody).path("fieldErrors");
            List<String> messages = new ArrayList<>();
            fields.forEach(message -> {
                if (message.isTextual() && !message.asText().isBlank()) {
                    messages.add(message.asText().trim());
                }
            });
            if (messages.isEmpty()) {
                return fallback;
            }
            String joined = String.join("; ", messages);
            return joined.length() > MAX_DETAIL_LENGTH ? joined.substring(0, MAX_DETAIL_LENGTH) : joined;
        } catch (Exception e) {
            return fallback;
        }
    }
}
