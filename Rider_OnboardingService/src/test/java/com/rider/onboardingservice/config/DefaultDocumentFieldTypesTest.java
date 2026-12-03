package com.rider.onboardingservice.config;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.service.OnboardingSchemaValidator;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The default forms' DOCUMENT fields name Rider_DMS's prebuilt document types, each filed under that type's own category
 * (DMS refuses an upload naming a type under another category).
 */
class DefaultDocumentFieldTypesTest {

    private static List<SchemaField> documentFields(OnboardingSchemaDefinition definition) {
        return definition.getSteps().stream().flatMap(step -> step.getFields().stream())
                .filter(field -> field.getType() == FieldType.DOCUMENT).toList();
    }

    private static Map<String, String> typeByKey(OnboardingSchemaDefinition definition) {
        Map<String, String> types = new LinkedHashMap<>();
        documentFields(definition).forEach(field -> types.put(field.getKey(), field.getDocumentType()));
        return types;
    }

    @Test
    void driverDocumentsNameTheirPrebuiltDriverTypes() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("aadhaarCard", "DRIVER_AADHAAR");
        expected.put("drivingLicense", "DRIVING_LICENCE");
        expected.put("vehicleRc", "VEHICLE_RC");
        expected.put("vehicleInsurance", "VEHICLE_INSURANCE");
        expected.put("profilePhoto", "DRIVER_PHOTO");
        expected.put("cancelledCheque", "DRIVER_BANK_PROOF");

        assertEquals(expected, typeByKey(DefaultOnboardingDefinitions.driverDefinition()));
    }

    @Test
    void everyDriverDocumentIsInTheDriverDocumentsCategoryAndStaysRequired() {
        documentFields(DefaultOnboardingDefinitions.driverDefinition()).forEach(field -> {
            assertEquals("driver-documents", field.getDocumentCategory(), field.getKey());
            assertEquals(true, field.isRequired(), field.getKey());
        });
    }

    @Test
    void theMatrimonySelfieIsACustomerPhoto() {
        List<SchemaField> fields = documentFields(DefaultOnboardingDefinitions.matrimonyMemberDefinition());
        assertEquals(1, fields.size());
        assertEquals("selfie", fields.get(0).getKey());
        assertEquals("CUSTOMER_PHOTO", fields.get(0).getDocumentType());
        assertEquals("customer-documents", fields.get(0).getDocumentCategory());
    }

    @Test
    void formsWithoutDocumentsAreUnchanged() {
        assertEquals(Map.of(), typeByKey(DefaultOnboardingDefinitions.customerDefinition()));
        assertEquals(Map.of(), typeByKey(DefaultOnboardingDefinitions.matrimonyAgentMemberDefinition()));
    }

    @Test
    void everyDefaultFormPassesAuthoringValidationWithItsDocumentTypes() {
        DefaultOnboardingDefinitions.BY_CODE.forEach((code, supplier) ->
                assertDoesNotThrow(() -> OnboardingSchemaValidator.validate(supplier.get()), code));
    }
}
