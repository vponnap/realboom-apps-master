package com.rider.onboardingservice.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The person-name and driver date-of-birth rules on their own. */
class BuiltInAnswerRulesTest {

    private final BuiltInAnswerRules rules = new BuiltInAnswerRules(
            Clock.fixed(Instant.parse("2026-11-08T23:30:00Z"), ZoneOffset.UTC), 18);

    @Test
    void personNameRule() {
        assertTrue(rules.isPersonNameKey("fullName"));
        assertTrue(rules.isPersonNameKey("accountHolderName"));
        assertFalse(rules.isPersonNameKey("nickname"));
        assertFalse(rules.isPersonNameKey(null));
        assertTrue(rules.isValidPersonName("  A. Kumar "));
        assertTrue(rules.isValidPersonName("రామ్"));
        assertFalse(rules.isValidPersonName("Ravi 2"));
        assertFalse(rules.isValidPersonName(null));
    }

    @Test
    void onlyADriversGivenDateOfBirthIsChecked() {
        assertEquals(Optional.empty(), rules.dateOfBirthProblem("CUSTOMER", Map.of("dateOfBirth", "2020-01-01"), k -> null));
        assertEquals(Optional.empty(), rules.dateOfBirthProblem("DRIVER", Map.of(), k -> null));
        assertEquals(Optional.empty(), rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", " "), k -> null));
        assertEquals(Optional.empty(), rules.dateOfBirthProblem("DRIVER", null, k -> null));
    }

    @Test
    void theFormLabelIsUsedWhenThereIsOneAndADefaultOtherwise() {
        assertEquals(Optional.of("DOB: you must be at least 18 years old to register as a driver."),
                rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2010-01-01"), k -> "DOB"));
        assertEquals(Optional.of("Date of Birth: you must be at least 18 years old to register as a driver."),
                rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2010-01-01"), k -> null));
    }

    @Test
    void theBoundaryIsTheEighteenthBirthdayInUtc() {
        assertEquals(Optional.empty(), rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2008-11-08"), k -> null));
        assertTrue(rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2008-11-09"), k -> null).isPresent());
        assertEquals(Optional.of("Date of Birth: cannot be in the future."),
                rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2026-11-09"), k -> null));
        assertEquals(Optional.of("Date of Birth: must be a valid date (YYYY-MM-DD)."),
                rules.dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2008-02-30"), k -> null));
    }

    @Test
    void defaultsAreEighteenYears() {
        assertTrue(BuiltInAnswerRules.withDefaults()
                .dateOfBirthProblem("DRIVER", Map.of("dateOfBirth", "2099-01-01"), k -> null).isPresent());
    }
}
