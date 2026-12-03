package com.rider.onboardingservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The matrimony profile rules, judged on a fixed date. */
class MatrimonyProfileRulesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 27);

    private static List<String> check(Map<String, Object> answers, int minimumAge) {
        return MatrimonyProfileRules.validate(answers, key -> "dateOfBirth".equals(key) ? "Date of birth" : null, TODAY, minimumAge);
    }

    @Test
    void aCompleteValidProfilePasses() {
        assertTrue(check(Map.of("gender", "MALE", "maritalStatus", "NEVER_MARRIED", "dateOfBirth", "1995-04-01", "heightCm", "172"), 18).isEmpty());
    }

    @Test
    void absentAnswersAreNotJudged() {
        assertTrue(check(Map.of(), 18).isEmpty());
        assertTrue(check(Map.of("dateOfBirth", " ", "heightCm", ""), 18).isEmpty());
    }

    @Test
    void todayAndTheFutureAreNotInThePast() {
        assertEquals(List.of("Date of birth: must be in the past"), check(Map.of("dateOfBirth", "2026-10-27"), 18));
        assertEquals(List.of("Date of birth: must be in the past"), check(Map.of("dateOfBirth", "2030-01-01"), 18));
    }

    @Test
    void theMinimumAgeIsInclusiveOfTheBirthday() {
        assertTrue(check(Map.of("dateOfBirth", "2008-10-27"), 18).isEmpty());
        assertEquals(List.of("Date of birth: means you are younger than the minimum age of 18 years"),
                check(Map.of("dateOfBirth", "2008-10-28"), 18));
        assertTrue(check(Map.of("dateOfBirth", "2020-01-01"), 0).isEmpty());
    }

    @Test
    void aDateThatIsNotIsoIsRejected() {
        assertEquals(List.of("Date of birth: must be a valid date (YYYY-MM-DD)"), check(Map.of("dateOfBirth", "27-10-1995"), 18));
    }

    @Test
    void codesAndHeightOutsideTheApiRulesAreRejectedWithTheKeyWhenThereIsNoLabel() {
        List<String> errors = check(Map.of("gender", "OTHER", "maritalStatus", "Single", "heightCm", "49"), 18);
        assertEquals(3, errors.size());
        assertTrue(errors.contains("gender: is not a valid choice"));
        assertTrue(errors.contains("maritalStatus: is not a valid choice"));
        assertTrue(errors.contains("heightCm: must be a whole number from 50 to 272 cm"));
        assertEquals(1, check(Map.of("heightCm", "273"), 18).size());
        assertEquals(1, check(Map.of("heightCm", "abc"), 18).size());
        assertEquals(1, check(Map.of("heightCm", "170.5"), 18).size());
        assertTrue(check(Map.of("heightCm", "272"), 18).isEmpty());
        assertTrue(check(Map.of("heightCm", 50), 18).isEmpty());
    }
}
