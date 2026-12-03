package com.rider.onboardingservice.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkflowAnswerVariablesTest {

    @Test
    void onlyTheListedAnswersArePassedAndNamedWithAnAnswerPrefix() {
        Map<String, Object> answers = Map.of("vehicleType", "  SUV ", "city", "Pune", "seats", 7, "insured", true, "mobile", "+919876543210");

        Map<String, Object> variables = WorkflowAnswerVariables.from(answers, "vehicleType, seats ,insured");

        assertEquals(Map.of("answer_vehicleType", "SUV", "answer_seats", 7, "answer_insured", true), variables);
    }

    @Test
    void anythingThatIsNotPlainTextNumberOrBooleanIsLeftOut() {
        Map<String, Object> answers = Map.of("licenceDoc", List.of("doc-1"), "profile", Map.of("a", 1), "blank", "   ");

        assertTrue(WorkflowAnswerVariables.from(answers, "licenceDoc,profile,blank,missing").isEmpty());
    }

    @Test
    void nothingIsPassedByDefaultAndBadKeysAreIgnored() {
        assertTrue(WorkflowAnswerVariables.from(Map.of("a", "x"), "").isEmpty());
        assertTrue(WorkflowAnswerVariables.from(Map.of("a", "x"), null).isEmpty());
        assertTrue(WorkflowAnswerVariables.from(Map.of("bad-key", "x"), "bad-key").isEmpty());
        assertEquals(200, ((String) WorkflowAnswerVariables.from(Map.of("long", "y".repeat(500)), "long").get("answer_long")).length());
    }
}
