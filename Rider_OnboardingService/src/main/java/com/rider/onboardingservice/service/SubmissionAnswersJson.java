package com.rider.onboardingservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.exception.OnboardingException;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/** Reads and writes the JSON copy of a submission's answers ({@code onboarding_submissions.answers}). */
public final class SubmissionAnswersJson {

    private static final TypeReference<Map<String, Object>> ANSWERS_TYPE = new TypeReference<>() {
    };

    private SubmissionAnswersJson() {
    }

    /** The answers as JSON. */
    public static String write(ObjectMapper objectMapper, Map<String, Object> answers) {
        try {
            return objectMapper.writeValueAsString(answers);
        } catch (JsonProcessingException e) {
            throw new OnboardingException("Unable to serialize submission answers.");
        }
    }

    /** The answers stored as JSON, as a mutable map (empty for no JSON). */
    public static Map<String, Object> read(ObjectMapper objectMapper, String json) {
        if (!StringUtils.hasText(json)) {
            return new HashMap<>();
        }
        try {
            return new HashMap<>(objectMapper.readValue(json, ANSWERS_TYPE));
        } catch (JsonProcessingException e) {
            throw new OnboardingException("Unable to deserialize submission answers.");
        }
    }
}
