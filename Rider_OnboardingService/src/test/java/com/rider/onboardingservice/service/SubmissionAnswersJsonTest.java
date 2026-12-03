package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.exception.OnboardingException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The JSON copy of a submission's answers round-trips, empty JSON reads as no answers, and broken JSON is refused. */
class SubmissionAnswersJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void roundTripsAndReadsAMutableMap() {
        String json = SubmissionAnswersJson.write(mapper, Map.of("email", "a@example.com", "heightCm", 170));
        Map<String, Object> read = SubmissionAnswersJson.read(mapper, json);

        assertEquals(Map.of("email", "a@example.com", "heightCm", 170), read);
        read.put("extra", true);
        assertEquals(true, read.get("extra"));
    }

    @Test
    void blankJsonIsNoAnswers() {
        assertTrue(SubmissionAnswersJson.read(mapper, null).isEmpty());
        assertTrue(SubmissionAnswersJson.read(mapper, " ").isEmpty());
    }

    @Test
    void brokenJsonIsRefused() {
        assertThrows(OnboardingException.class, () -> SubmissionAnswersJson.read(mapper, "{not json"));
        assertThrows(OnboardingException.class, () -> SubmissionAnswersJson.write(mapper, Map.of("self", new Object())));
    }
}
