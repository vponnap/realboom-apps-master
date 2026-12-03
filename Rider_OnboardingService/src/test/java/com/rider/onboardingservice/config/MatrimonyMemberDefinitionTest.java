package com.rider.onboardingservice.config;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The matrimony onboarding form follows the matrimony app's create-profile wizard (matrimonial-flutter). */
class MatrimonyMemberDefinitionTest {

    private final OnboardingSchemaDefinition definition = DefaultOnboardingDefinitions.matrimonyMemberDefinition();

    private SchemaField field(String key) {
        return definition.getSteps().stream().flatMap(step -> step.getFields().stream())
                .filter(field -> key.equals(field.getKey())).findFirst()
                .orElseThrow(() -> new AssertionError("missing field " + key));
    }

    @Test
    void followsTheWizardsStepsInOrderAfterTheContactStep() {
        assertEquals(List.of("Contact Details", "The Basics", "Community & Faith", "Education & career",
                        "Where You Live", "Lifestyle & Family", "About You", "Verify With a Live Photo"),
                definition.getSteps().stream().map(SchemaStep::getTitle).toList());
    }

    @Test
    void requiresExactlyWhatTheAppRequiresPlusTheAccountContactAndConsent() {
        List<String> required = definition.getSteps().stream().flatMap(step -> step.getFields().stream())
                .filter(SchemaField::isRequired).map(SchemaField::getKey).toList();

        assertEquals(List.of("mobile", "email", "fullName", "gender", "dateOfBirth", "maritalStatus", "selfie", "acceptTerms"),
                required);
    }

    @Test
    void selectOptionsAreTheApiEnumCodes() {
        assertEquals(List.of("MALE", "FEMALE"), field("gender").getOptions());
        assertEquals(List.of("NEVER_MARRIED", "DIVORCED", "WIDOWED", "AWAITING_DIVORCE"), field("maritalStatus").getOptions());
        assertEquals(List.of("VEGETARIAN", "NON_VEGETARIAN", "EGGETARIAN", "VEGAN"), field("diet").getOptions());
        assertEquals(List.of("SLIM", "AVERAGE", "ATHLETIC", "HEAVY"), field("bodyType").getOptions());
        assertEquals(List.of("NUCLEAR", "JOINT"), field("familyType").getOptions());
        assertEquals(List.of("TRADITIONAL", "MODERATE", "LIBERAL"), field("familyValues").getOptions());
        assertEquals(List.of("SELF", "PARENT", "SIBLING", "RELATIVE", "FRIEND"), field("createdBy").getOptions());
    }

    @Test
    void appliesTheSameLimitsAsTheApiAndTheApp() {
        assertEquals(50.0, field("heightCm").getMinValue());
        assertEquals(272.0, field("heightCm").getMaxValue());
        assertEquals(0.0, field("annualIncome").getMinValue());
        assertEquals(500, field("aboutMe").getMaxLength());
        assertEquals(FieldType.DATE, field("dateOfBirth").getType());

        Pattern name = Pattern.compile(field("fullName").getPattern());
        assertTrue(name.matcher("K. Reddy").matches());
        assertTrue(name.matcher("Mary-Jane").matches());
        assertTrue(!name.matcher("R2D2").matches());
    }

    @Test
    void theLiveSelfieIsARequiredPhotoDocument() {
        assertEquals(FieldType.DOCUMENT, field("selfie").getType());
        // Filed as DMS's prebuilt CUSTOMER_PHOTO type, under that type's own category (DMS refuses any other).
        assertEquals("customer-documents", field("selfie").getDocumentCategory());
        assertEquals("CUSTOMER_PHOTO", field("selfie").getDocumentType());
    }

    @Test
    void keepsTheKeysAccountCreationReadsAndKeysAreUnique() {
        assertEquals(FieldType.PHONE, field("mobile").getType());
        assertEquals(FieldType.EMAIL, field("email").getType());
        List<String> keys = definition.getSteps().stream().flatMap(step -> step.getFields().stream())
                .map(SchemaField::getKey).toList();
        assertEquals(keys.size(), keys.stream().distinct().count());
    }

    @Test
    void isOfferedByLoadDefaults() {
        assertTrue(DefaultOnboardingDefinitions.BY_CODE.containsKey(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE));
    }
}
