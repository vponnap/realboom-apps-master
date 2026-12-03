package com.rider.onboardingservice.service;

import com.rider.onboardingservice.config.DefaultOnboardingDefinitions;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.OnboardingException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OnboardingSchemaValidatorTest {

    private static SchemaField field(String key) {
        SchemaField f = new SchemaField();
        f.setKey(key);
        f.setLabel(key);
        f.setType(FieldType.TEXT);
        return f;
    }

    private static SchemaStep step(String key, SchemaField... fields) {
        SchemaStep s = new SchemaStep();
        s.setKey(key);
        s.setTitle(key);
        s.getFields().addAll(List.of(fields));
        return s;
    }

    private static OnboardingSchemaDefinition form(SchemaStep... steps) {
        OnboardingSchemaDefinition d = new OnboardingSchemaDefinition();
        d.getSteps().addAll(List.of(steps));
        return d;
    }

    private static String problem(OnboardingSchemaDefinition definition) {
        return assertThrows(OnboardingException.class, () -> OnboardingSchemaValidator.validate(definition)).getMessage();
    }

    @Test
    void aSoundFormPasses() {
        SchemaField phone = field("phone");
        phone.setPattern("^\\+[1-9]\\d{6,14}$");
        phone.setMinLength(7);
        phone.setMaxLength(15);
        SchemaField age = field("age");
        age.setMinValue(18.0);
        age.setMaxValue(65.0);
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("a", phone), step("b", age))));
    }

    @Test
    void anEmptyStepWithNoTitleOrFieldsIsFine() {
        SchemaStep bare = new SchemaStep();
        bare.setKey("k");
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(bare)));
    }

    @Test
    void everyBuiltInDefaultFormPasses() {
        DefaultOnboardingDefinitions.BY_CODE.forEach((code, supplier) ->
                assertEquals(List.of(), OnboardingSchemaValidator.problemsOf(supplier.get()), "default form of " + code));
    }

    @Test
    void aPatternThatDoesNotCompileNamesTheField() {
        SchemaField f = field("licence");
        f.setPattern("[");
        assertTrue(problem(form(step("a", f))).contains("field 'licence': the pattern is not a valid regular expression"));
    }

    @Test
    void anEscapedBracketPatternIsValidButAnUnclosedOneIsNot() {
        SchemaField f = field("licence");
        f.setPattern("\\[");
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("a", f))));
        f.setPattern("(abc");
        assertTrue(problem(form(step("a", f))).contains("'licence'"));
    }

    @Test
    void aVeryLongPatternIsRefused() {
        SchemaField f = field("code");
        f.setPattern("a".repeat(SchemaValidationConstants.MAX_PATTERN_LENGTH + 1));
        assertTrue(problem(form(step("a", f))).contains("longer than " + SchemaValidationConstants.MAX_PATTERN_LENGTH));
        f.setPattern("a".repeat(SchemaValidationConstants.MAX_PATTERN_LENGTH));
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("a", f))));
    }

    @Test
    void aMinimumLengthAboveTheMaximumIsRefused() {
        SchemaField f = field("name");
        f.setMinLength(10);
        f.setMaxLength(2);
        assertTrue(problem(form(step("a", f))).contains("field 'name': minimum length (10) is greater than maximum length (2)"));
    }

    @Test
    void equalLengthBoundsAndOneSidedBoundsAreFine() {
        SchemaField same = field("pin");
        same.setMinLength(4);
        same.setMaxLength(4);
        SchemaField onlyMin = field("a");
        onlyMin.setMinLength(3);
        SchemaField onlyMax = field("b");
        onlyMax.setMaxLength(0);
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("s", same, onlyMin, onlyMax))));
    }

    @Test
    void negativeLengthsAreRefused() {
        SchemaField f = field("name");
        f.setMinLength(-1);
        assertTrue(problem(form(step("a", f))).contains("cannot be negative"));
        f.setMinLength(null);
        f.setMaxLength(-5);
        assertTrue(problem(form(step("a", f))).contains("cannot be negative"));
    }

    @Test
    void aMinimumValueAboveTheMaximumIsRefused() {
        SchemaField f = field("age");
        f.setMinValue(65.5);
        f.setMaxValue(18.0);
        assertTrue(problem(form(step("a", f))).contains("minimum value (65.5) is greater than maximum value (18)"));
    }

    @Test
    void valueBoundsMustBeRealNumbers() {
        SchemaField f = field("age");
        f.setMinValue(Double.NaN);
        assertTrue(problem(form(step("a", f))).contains("real numbers"));
        f.setMinValue(0.0);
        f.setMaxValue(Double.POSITIVE_INFINITY);
        assertTrue(problem(form(step("a", f))).contains("real numbers"));
    }

    @Test
    void fieldKeysMustBeUniqueAcrossTheWholeForm() {
        String message = problem(form(step("a", field("email")), step("b", field("email"))));
        assertTrue(message.contains("field key 'email' is used more than once (step 'b')"));
    }

    @Test
    void stepKeysMustBeUniqueAndPresent() {
        assertTrue(problem(form(step("a"), step("a"))).contains("step key 'a' is used more than once"));
        SchemaStep unnamed = new SchemaStep();
        assertTrue(problem(form(unnamed)).contains("step 1 has no key"));
    }

    @Test
    void aFieldWithoutAKeyIsRefused() {
        SchemaField blank = field(" ");
        assertTrue(problem(form(step("a", blank))).contains("a field in step 'a' has no key"));
    }

    @Test
    void aMissingStepsListIsRefused() {
        OnboardingSchemaDefinition none = new OnboardingSchemaDefinition();
        none.setSteps(null);
        assertTrue(problem(none).contains("no steps list"));
        assertTrue(problem(null).contains("no steps list"));
    }

    @Test
    void severalProblemsAreReportedTogetherAndCapped() {
        SchemaField bad = field("name");
        bad.setMinLength(10);
        bad.setMaxLength(2);
        bad.setPattern("[");
        String message = problem(form(step("a", bad), step("a")));
        assertTrue(message.startsWith(SchemaValidationConstants.MESSAGE_PREFIX));
        assertTrue(message.contains("regular expression") && message.contains("minimum length") && message.contains("step key 'a'"));

        SchemaStep many = step("many");
        for (int i = 0; i < SchemaValidationConstants.MAX_REPORTED_PROBLEMS + 3; i++) {
            SchemaField f = field("f" + i);
            f.setMinLength(5);
            f.setMaxLength(1);
            many.getFields().add(f);
        }
        assertTrue(problem(form(many)).endsWith("(and 3 more)"));
    }

    private static SchemaField documentField(String key, String documentType) {
        SchemaField f = field(key);
        f.setType(FieldType.DOCUMENT);
        f.setDocumentCategory("driver-documents");
        f.setDocumentType(documentType);
        return f;
    }

    @Test
    void aDocumentTypeInUpperSnakeFromThreeToSixtyCharactersIsAccepted() {
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("docs",
                documentField("a", "DRIVER_AADHAAR"),
                documentField("b", "ABC"),
                documentField("c", "A" + "_".repeat(58) + "Z"),
                documentField("d", "VEHICLE_RC2")))));
    }

    @Test
    void aFormWithoutDocumentTypesStillPassesAsOldPublishedFormsDo() {
        // A form authored before document types existed: DOCUMENT fields carry only a category.
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(form(step("docs",
                documentField("licence", null), documentField("rc", ""), documentField("photo", "   ")))));
    }

    @Test
    void aMalformedDocumentTypeNamesTheField() {
        for (String bad : List.of("AB", "A".repeat(61), "driver_aadhaar", "Driver_Aadhaar", "1ABC", "_ABC",
                "DRIVER-AADHAAR", "DRIVER AADHAAR", " DRIVER_AADHAAR")) {
            String message = problem(form(step("docs", documentField("aadhaar", bad))));
            assertTrue(message.contains("field 'aadhaar': the document type must be 3 to 60"), bad + " -> " + message);
        }
    }

    @Test
    void anOldPublishedFormJsonWithoutDocumentTypeReadsAndValidates() throws Exception {
        String stored = "{\"steps\":[{\"key\":\"docs\",\"title\":\"Docs\",\"fields\":[{\"key\":\"aadhaarCard\","
                + "\"label\":\"Aadhaar\",\"type\":\"DOCUMENT\",\"required\":true,\"documentCategory\":\"aadhaar_card\"}]}]}";
        OnboardingSchemaDefinition definition = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(stored, OnboardingSchemaDefinition.class);

        SchemaField field = definition.getSteps().get(0).getFields().get(0);
        assertEquals("aadhaar_card", field.getDocumentCategory());
        assertEquals(null, field.getDocumentType());
        assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(definition));
    }
}
