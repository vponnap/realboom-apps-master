package com.rider.onboardingservice.config;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.OnboardingSchemaResponse;
import com.rider.onboardingservice.dto.OnboardingTypeRequest;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import com.rider.onboardingservice.service.OnboardingTypeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The agent-assisted registration form: member profile steps without verification, plus an offline payment step. */
class MatrimonyAgentMemberDefinitionTest {

    private static final String TYPE = ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE;
    private final OnboardingSchemaDefinition definition = DefaultOnboardingDefinitions.matrimonyAgentMemberDefinition();

    private List<SchemaField> fields() {
        return definition.getSteps().stream().flatMap(step -> step.getFields().stream()).toList();
    }

    private SchemaField field(String key) {
        return fields().stream().filter(f -> key.equals(f.getKey())).findFirst()
                .orElseThrow(() -> new AssertionError("missing field " + key));
    }

    @Test
    void stepsAreAccountThenProfileThenPayment() {
        assertEquals(List.of("account", "basics", "community_faith", "education_career", "location", "lifestyle_family",
                        "about_you", "payment"),
                definition.getSteps().stream().map(SchemaStep::getKey).toList());
    }

    @Test
    void requiresOnlyContactAndTheCoreProfileFields() {
        assertEquals(List.of("email", "mobile", "fullName", "gender", "dateOfBirth", "maritalStatus"),
                fields().stream().filter(SchemaField::isRequired).map(SchemaField::getKey).toList());
    }

    @Test
    void hasNoSelfieConsentOrReferralCode() {
        List<String> keys = fields().stream().map(SchemaField::getKey).toList();
        assertFalse(keys.contains("selfie"));
        assertFalse(keys.contains("acceptTerms"));
        assertFalse(keys.contains("referralCode"));
        assertEquals(keys.size(), keys.stream().distinct().count());
    }

    @Test
    void profileFieldsMatchTheMemberFormExactly() {
        List<SchemaField> member = DefaultOnboardingDefinitions.matrimonyMemberDefinition().getSteps().stream()
                .filter(s -> !List.of("contact", "verification").contains(s.getKey()))
                .flatMap(s -> s.getFields().stream()).toList();
        List<SchemaField> agent = definition.getSteps().stream()
                .filter(s -> !List.of("account", "payment").contains(s.getKey()))
                .flatMap(s -> s.getFields().stream()).toList();
        assertEquals(member, agent);
    }

    @Test
    void paymentStepOffersOfflineModesOnly() {
        assertEquals(FieldType.CHECKBOX, field("feeCollected").getType());
        assertEquals(FieldType.SELECT, field("paymentMode").getType());
        assertEquals(List.of("CASH", "UPI", "BANK_TRANSFER", "CHEQUE", "OTHER"), field("paymentMode").getOptions());
        assertEquals(FieldType.TEXT, field("paymentReference").getType());
        assertEquals(200, field("paymentReference").getMaxLength());
        assertEquals(FieldType.CHECKBOX, field("consentCollected").getType());
        assertFalse(field("consentCollected").isRequired(), "the matrimony API requires it when the deployment asks for consent");
        assertEquals(FieldType.EMAIL, field("email").getType());
        assertEquals(FieldType.PHONE, field("mobile").getType());
    }

    @Test
    void isOfferedByLoadDefaults() {
        assertTrue(DefaultOnboardingDefinitions.BY_CODE.containsKey(TYPE));
    }

    @Test
    void seederAddsTheTypeWithoutReviewWhenMissingAndLeavesExistingTypesAlone() {
        OnboardingTypeRepository repo = mock(OnboardingTypeRepository.class);
        OnboardingTypeService types = mock(OnboardingTypeService.class);
        OnboardingSchemaService schemas = mock(OnboardingSchemaService.class);
        when(repo.existsByCode(anyString())).thenReturn(true);
        when(repo.existsByCode(TYPE)).thenReturn(false);
        when(schemas.listVersions(anyString())).thenReturn(List.of(mock(OnboardingSchemaResponse.class)));
        when(schemas.listVersions(TYPE)).thenReturn(List.of());
        OnboardingSchemaResponse draft = mock(OnboardingSchemaResponse.class);
        when(draft.getVersion()).thenReturn(1);
        when(schemas.createDraft(eq(TYPE), any())).thenReturn(draft);

        new DefaultOnboardingSeeder(repo, types, schemas).run();

        ArgumentCaptor<OnboardingTypeRequest> created = ArgumentCaptor.forClass(OnboardingTypeRequest.class);
        verify(types).create(created.capture());
        assertEquals(TYPE, created.getValue().getCode());
        assertFalse(created.getValue().isRequiresReview());
        verify(schemas).createDraft(eq(TYPE), any());
        verify(schemas).publish(TYPE, 1);
        verify(schemas, never()).createDraft(eq("CUSTOMER"), any());
        verify(schemas, never()).createDraft(eq(ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE), any());
    }

    @Test
    void anAgentFormPublishedBeforeTheConsentFieldIsRepublishedWithIt() {
        OnboardingTypeRepository repo = mock(OnboardingTypeRepository.class);
        OnboardingTypeService types = mock(OnboardingTypeService.class);
        OnboardingSchemaService schemas = mock(OnboardingSchemaService.class);
        when(repo.existsByCode(anyString())).thenReturn(true);
        when(schemas.listVersions(anyString())).thenReturn(List.of(mock(OnboardingSchemaResponse.class)));
        OnboardingSchemaEntity entity = mock(OnboardingSchemaEntity.class);
        when(schemas.getActivePublishedEntity(anyString())).thenReturn(entity);
        // an old agent form: has 'mobile' (so the older self-heal passes) but no consent field
        SchemaField mobile = new SchemaField();
        mobile.setKey("mobile");
        SchemaStep oldStep = new SchemaStep();
        oldStep.setKey("account");
        oldStep.setFields(List.of(mobile));
        OnboardingSchemaDefinition old = new OnboardingSchemaDefinition();
        old.setSteps(List.of(oldStep));
        when(schemas.readDefinition(entity)).thenReturn(old);
        OnboardingSchemaResponse draft = mock(OnboardingSchemaResponse.class);
        when(draft.getVersion()).thenReturn(2);
        when(schemas.createDraft(eq(TYPE), any())).thenReturn(draft);

        new DefaultOnboardingSeeder(repo, types, schemas).run();

        verify(schemas).createDraft(eq(TYPE), any());
        verify(schemas).publish(TYPE, 2);
    }
}
