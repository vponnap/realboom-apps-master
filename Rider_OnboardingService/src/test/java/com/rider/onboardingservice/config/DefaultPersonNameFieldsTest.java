package com.rider.onboardingservice.config;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.service.BuiltInAnswerRuleConstants;
import com.rider.onboardingservice.service.OnboardingSchemaValidator;
import org.junit.jupiter.api.Test;

import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The default CUSTOMER and DRIVER forms carry the shared person-name rule on their name fields, with length limits kept. */
class DefaultPersonNameFieldsTest {

    private static final String MESSAGE = "Name may contain only letters, spaces, '.', apostrophe and hyphen.";

    private static SchemaField field(OnboardingSchemaDefinition definition, String key) {
        return definition.getSteps().stream().flatMap(step -> step.getFields().stream())
                .filter(f -> Objects.equals(key, f.getKey())).findFirst().orElseThrow();
    }

    private static void assertNameField(SchemaField field, int maxLength) {
        assertEquals(FieldType.TEXT, field.getType());
        assertEquals(BuiltInAnswerRuleConstants.PERSON_NAME_REGEX, field.getPattern());
        assertEquals(MESSAGE, field.getPatternErrorMessage());
        assertEquals(2, field.getMinLength());
        assertEquals(maxLength, field.getMaxLength());
        Pattern pattern = Pattern.compile(field.getPattern());
        for (String ok : new String[] {"Ravi Kumar", "राम कुमार", "முருகன்",
                "O'Brien", "O’Brien", "Jean-Luc", "A. Kumar"}) {
            assertTrue(pattern.matcher(ok).matches(), ok);
        }
        for (String bad : new String[] {"Ravi123", "1Ravi", "Ravi_K", "-Ravi", " Ravi"}) {
            assertFalse(pattern.matcher(bad).matches(), bad);
        }
    }

    @Test
    void customerAndDriverNameFieldsCarryThePattern() {
        assertNameField(field(DefaultOnboardingDefinitions.customerDefinition(), "fullName"), 80);
        OnboardingSchemaDefinition driver = DefaultOnboardingDefinitions.driverDefinition();
        assertNameField(field(driver, "fullName"), 80);
        assertNameField(field(driver, "accountHolderName"), 100);
    }

    @Test
    void theDefaultFormsStillPassTheSchemaValidator() {
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(DefaultOnboardingDefinitions.customerDefinition()));
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(DefaultOnboardingDefinitions.driverDefinition()));
    }
}
