package com.matrimonial.api.service.onboarding;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.matrimonial.api.dto.CreateProfileRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The answers of the {@code MATRIMONY_AGENT_MEMBER} form, rebuilt from what the agent submitted: the account step
 * ({@code email}, {@code mobile}) and every profile answer under its field name (the form's profile keys are the
 * {@link CreateProfileRequest} field names). Blank answers are left out, dates are ISO ({@code 1995-04-12}) and choices
 * their codes. The fee step (collected, payment mode and reference, consent, plan) is deliberately not included: it is
 * recorded by the payment flow here, not in the onboarding answers.
 */
public final class AgentSignupAnswers {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .serializationInclusion(JsonInclude.Include.NON_NULL)
            .build();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private AgentSignupAnswers() {
    }

    /** The form answers for the customer with this (normalised) email and E.164 mobile and this profile. */
    public static Map<String, Object> of(String email, String mobile, CreateProfileRequest profile) {
        Map<String, Object> answers = new LinkedHashMap<>();
        putIfText(answers, OnboardingRecordConstants.ANSWER_EMAIL, email);
        putIfText(answers, OnboardingRecordConstants.ANSWER_MOBILE, mobile);
        if (profile != null) {
            MAPPER.convertValue(profile, MAP_TYPE).forEach((key, value) -> {
                if (!(value instanceof String text && text.isBlank())) {
                    answers.put(key, value);
                }
            });
        }
        return answers;
    }

    private static void putIfText(Map<String, Object> answers, String key, String value) {
        if (value != null && !value.isBlank()) {
            answers.put(key, value);
        }
    }
}
