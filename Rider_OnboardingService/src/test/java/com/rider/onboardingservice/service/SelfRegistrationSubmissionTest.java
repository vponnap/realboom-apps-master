package com.rider.onboardingservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.config.SelfRegistrationProperties;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.SelfRegistrationException;
import com.rider.onboardingservice.integration.provisioning.SelfRegisterVerificationClient;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;

/** Submitting the public matrimony sign-up: the email proof, review off by default, and no other type affected. */
class SelfRegistrationSubmissionTest {
    private static final String TYPE = "MATRIMONY_MEMBER";

    private OnboardingSubmissionRepository repository;
    private OnboardingSchemaService schemas;
    private OnboardingTypeRepository types;
    private WorkflowServiceClient workflow;
    private AccountProvisioningService provisioning;
    private ApplicantNotifier notifier;
    private SubmissionAnswerStore answerStore;
    private SelfRegisterVerificationClient verification;
    private OnboardingSubmissionService service;
    private OnboardingSubmissionEntity entity;
    private OnboardingTypeEntity type;
    private OnboardingSchemaEntity schemaEntity;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        schemas = mock(OnboardingSchemaService.class);
        types = mock(OnboardingTypeRepository.class);
        workflow = mock(WorkflowServiceClient.class);
        provisioning = mock(AccountProvisioningService.class);
        notifier = mock(ApplicantNotifier.class);
        answerStore = mock(SubmissionAnswerStore.class);
        verification = mock(SelfRegisterVerificationClient.class);
        service = new OnboardingSubmissionService(repository, schemas, types, workflow, provisioning, new ObjectMapper(), notifier, answerStore, BuiltInAnswerRules.withDefaults());
        ReflectionTestUtils.setField(service, "selfUrl", "http://self");
        ReflectionTestUtils.setField(service, "answerVariableKeys", "");
        useSettings(SelfRegistrationProperties.defaults());

        entity = new OnboardingSubmissionEntity();
        entity.setId("s1");
        entity.setTypeCode(TYPE);
        entity.setSchemaVersion(1);
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        entity.setAnswers("{\"fullName\":\"Jane\",\"email\":\"Jane@Example.com\",\"mobile\":\"+919876543210\",\"emailVerificationToken\":\"tok\"}");
        when(repository.findById("s1")).thenReturn(Optional.of(entity));
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(i -> i.getArgument(0));

        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        SchemaStep step = new SchemaStep();
        SchemaField name = new SchemaField();
        name.setKey("fullName");
        name.setType(FieldType.TEXT);
        name.setRequired(true);
        step.setFields(new ArrayList<>(List.of(name)));
        definition.setSteps(new ArrayList<>(List.of(step)));
        schemaEntity = new OnboardingSchemaEntity();
        when(schemas.getVersionOrThrow(TYPE, 1)).thenReturn(schemaEntity);
        when(schemas.readDefinition(schemaEntity)).thenReturn(definition);

        type = new OnboardingTypeEntity();
        type.setCode(TYPE);
        type.setRequiresReview(true);
        when(types.findByCode(TYPE)).thenReturn(Optional.of(type));
        when(provisioning.provision(eq(TYPE), anyMap(), any(), any(), any())).thenReturn("user-1");
    }

    private void useSettings(SelfRegistrationProperties properties) {
        ReflectionTestUtils.setField(service, "selfRegistration", new SelfRegistrationGate(properties, verification, Clock.systemUTC()));
    }

    /** Adds the matrimony schema's required "Live selfie" document field to the schema in use. */
    private void requireSelfie() {
        OnboardingSchemaDefinition definition = schemas.readDefinition(schemaEntity);
        SchemaField selfie = new SchemaField();
        selfie.setKey("selfie");
        selfie.setLabel("Live selfie");
        selfie.setType(FieldType.DOCUMENT);
        selfie.setRequired(true);
        SchemaStep step = new SchemaStep();
        step.setFields(new ArrayList<>(List.of(selfie)));
        OnboardingSchemaDefinition withSelfie = new OnboardingSchemaDefinition();
        withSelfie.setSteps(new ArrayList<>(List.of(definition.getSteps().get(0), step)));
        when(schemas.readDefinition(schemaEntity)).thenReturn(withSelfie);
    }

    private void answersWith(String extraJson) {
        entity.setAnswers("{\"fullName\":\"Jane\",\"email\":\"Jane@Example.com\",\"mobile\":\"+919876543210\",\"emailVerificationToken\":\"tok\","
                + extraJson + "}");
    }

    private static String today(long yearsBack, long daysForward) {
        return java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(yearsBack).plusDays(daysForward).toString();
    }

    @Test
    void aDateOfBirthInTheFutureIsTurnedBackBeforeAnyAccountOrTokenIsUsed() {
        answersWith("\"dateOfBirth\":\"" + today(0, 1) + "\"");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(response.getRejectionReason().contains("dateOfBirth: must be in the past"));
        org.mockito.Mockito.verify(provisioning, org.mockito.Mockito.never()).provision(any(), anyMap(), any(), any(), any());
        org.mockito.Mockito.verify(verification, org.mockito.Mockito.never()).spend(any(), any(), any());
    }

    @Test
    void anApplicantYoungerThanTheMinimumAgeIsTurnedBack() {
        answersWith("\"dateOfBirth\":\"" + today(17, 0) + "\"");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(response.getRejectionReason().contains("minimum age of 18 years"));
    }

    @Test
    void theMinimumAgeCanBeTurnedOffAndAValidProfilePasses() {
        useSettings(new SelfRegistrationProperties(true, true, false, false, 10, true, 0));
        when(verification.spend("jane@example.com", "tok", "PASUPU_KUMKUMA_MATRIMONY_APP")).thenReturn(true);
        answersWith("\"dateOfBirth\":\"" + today(10, 0) + "\",\"gender\":\"FEMALE\"");

        assertEquals(SubmissionStatus.APPROVED, service.submit(TYPE, "s1").getStatus());
    }

    @Test
    void anUnknownGenderMaritalStatusOrHeightIsTurnedBackWithEveryProblemListed() {
        answersWith("\"gender\":\"Male\",\"maritalStatus\":\"Single\",\"heightCm\":\"20\"");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        String reason = response.getRejectionReason();
        org.junit.jupiter.api.Assertions.assertTrue(reason.contains("gender: is not a valid choice"));
        org.junit.jupiter.api.Assertions.assertTrue(reason.contains("maritalStatus: is not a valid choice"));
        org.junit.jupiter.api.Assertions.assertTrue(reason.contains("heightCm: must be a whole number from 50 to 272 cm"));
    }

    @Test
    void theAnswersMirrorDoesNotCountADeferredSelfieAsRequired() {
        requireSelfie();
        when(verification.spend("jane@example.com", "tok", "PASUPU_KUMKUMA_MATRIMONY_APP")).thenReturn(true);

        service.submit(TYPE, "s1");

        org.mockito.ArgumentCaptor<OnboardingSchemaDefinition> mirrored = org.mockito.ArgumentCaptor.forClass(OnboardingSchemaDefinition.class);
        org.mockito.Mockito.verify(answerStore).save(any(), any(), org.mockito.ArgumentMatchers.anyInt(), anyMap(), mirrored.capture());
        SchemaField mirroredSelfie = mirrored.getValue().getSteps().stream().flatMap(st -> st.getFields().stream())
                .filter(f -> "selfie".equals(f.getKey())).findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertFalse(mirroredSelfie.isRequired());
        // the stored form itself is left as it was
        org.junit.jupiter.api.Assertions.assertTrue(schemas.readDefinition(schemaEntity).getSteps().stream()
                .flatMap(st -> st.getFields().stream()).filter(f -> "selfie".equals(f.getKey())).findFirst().orElseThrow().isRequired());
    }

    @Test
    void aRequiredSelfieStaysRequiredInTheMirrorWhenDeferralIsOff() {
        useSettings(new SelfRegistrationProperties(true, true, false, false, 10, false, 18));
        requireSelfie();
        answersWith("\"selfie\":\"doc-1\"");
        when(verification.spend("jane@example.com", "tok", "PASUPU_KUMKUMA_MATRIMONY_APP")).thenReturn(true);

        service.submit(TYPE, "s1");

        org.mockito.ArgumentCaptor<OnboardingSchemaDefinition> mirrored = org.mockito.ArgumentCaptor.forClass(OnboardingSchemaDefinition.class);
        org.mockito.Mockito.verify(answerStore).save(any(), any(), org.mockito.ArgumentMatchers.anyInt(), anyMap(), mirrored.capture());
        org.junit.jupiter.api.Assertions.assertTrue(mirrored.getValue().getSteps().stream().flatMap(st -> st.getFields().stream())
                .filter(f -> "selfie".equals(f.getKey())).findFirst().orElseThrow().isRequired());
    }

    @Test
    void aRequiredSelfieIsNotDemandedFromAPublicSignUpWhileDocumentFieldsAreDeferred() {
        requireSelfie();
        when(verification.spend("jane@example.com", "tok", "PASUPU_KUMKUMA_MATRIMONY_APP")).thenReturn(true);

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.APPROVED, response.getStatus());
    }

    @Test
    void theSelfieIsDemandedAgainWhenTheDeferSwitchIsOff() {
        requireSelfie();
        useSettings(new SelfRegistrationProperties(true, true, false, false, 10, false, 18));

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        assertTrue(entity.getRejectionReason().contains("Live selfie: is required"));
        verify(verification, never()).spend(anyString(), anyString(), anyString());
    }

    @Test
    void deferringDocumentsNeverRelaxesAnyOtherRequiredField() {
        requireSelfie();
        entity.setAnswers("{\"email\":\"jane@example.com\",\"emailVerificationToken\":\"tok\"}");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        assertTrue(entity.getRejectionReason().contains("fullName: is required"));
        assertFalse(entity.getRejectionReason().contains("selfie"));
    }

    @Test
    void aRejectedSignUpWithABadMobileCanBeCorrectedAndResubmitted() {
        entity.setAnswers("{\"fullName\":\"Jane\",\"email\":\"jane@example.com\",\"mobile\":\"9876543210\",\"emailVerificationToken\":\"tok\"}");
        SchemaField mobile = new SchemaField();
        mobile.setKey("mobile");
        mobile.setLabel("Mobile Number");
        mobile.setType(FieldType.PHONE);
        mobile.setRequired(true);
        OnboardingSchemaDefinition definition = schemas.readDefinition(schemaEntity);
        definition.getSteps().get(0).getFields().add(mobile);
        when(verification.spend(anyString(), anyString(), anyString())).thenReturn(true);

        SubmissionResponse first = service.submit(TYPE, "s1");
        assertEquals(SubmissionStatus.REJECTED, first.getStatus());
        assertTrue(entity.getRejectionReason().contains("Mobile Number: must be a valid phone number"));

        service.patchAnswers(TYPE, "s1", Map.of("mobile", "+919876543210"));
        assertEquals(SubmissionStatus.APPROVED, service.submit(TYPE, "s1").getStatus());
    }

    @Test
    void aVerifiedSignUpIsApprovedAtOnceWithoutAReviewAndTheTokenIsNeitherStoredNorMirrored() {
        when(verification.spend("jane@example.com", "tok", "PASUPU_KUMKUMA_MATRIMONY_APP")).thenReturn(true);

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.APPROVED, response.getStatus());
        verify(verification).sendSetPasswordCode("jane@example.com");
        assertFalse(response.getAnswers().containsKey("emailVerificationToken"));
        assertEquals("jane@example.com", entity.getEmailVerifiedFor());
        verify(workflow, never()).startReview(anyString(), anyString(), anyString(), anyString(), anyMap());
        ArgumentCaptor<Map<String, Object>> mirrored = ArgumentCaptor.forClass(Map.class);
        verify(answerStore).save(eq("s1"), eq(TYPE), eq(1), mirrored.capture(), any());
        assertFalse(mirrored.getValue().containsKey("emailVerificationToken"));
    }

    @Test
    void withoutAValidTokenTheSubmissionIsRefusedAndNothingIsProvisioned() {
        when(verification.spend(anyString(), anyString(), anyString())).thenReturn(false);

        SelfRegistrationException refused = assertThrows(SelfRegistrationException.class, () -> service.submit(TYPE, "s1"));

        assertEquals("EMAIL_NOT_VERIFIED", refused.getErrorCode());
        verify(provisioning, never()).provision(anyString(), anyMap(), any(), any(), any());
        assertNull(entity.getEmailVerifiedFor());
    }

    @Test
    void anIncompleteFormIsRejectedWithoutSpendingTheApplicantsToken() {
        entity.setAnswers("{\"email\":\"jane@example.com\",\"emailVerificationToken\":\"tok\"}");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.REJECTED, response.getStatus());
        verify(verification, never()).spend(anyString(), anyString(), anyString());
    }

    @Test
    void aResubmitAfterAFailedAccountStepForTheSameAddressNeedsNoNewCode() {
        when(verification.spend(anyString(), anyString(), anyString())).thenReturn(true);
        when(provisioning.provision(eq(TYPE), anyMap(), any(), any(), any()))
                .thenThrow(new com.rider.onboardingservice.integration.provisioning.ProvisioningException("UAM down"))
                .thenReturn("user-1");

        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, service.submit(TYPE, "s1").getStatus());
        assertEquals(SubmissionStatus.APPROVED, service.submit(TYPE, "s1").getStatus());

        verify(verification, times(1)).spend(anyString(), anyString(), anyString());
    }

    @Test
    void theKillSwitchStopsASubmitBeforeAnythingIsSpentOrCreated() {
        useSettings(new SelfRegistrationProperties(false, true, false, false, 10, true, 18));

        SelfRegistrationException refused = assertThrows(SelfRegistrationException.class, () -> service.submit(TYPE, "s1"));

        assertEquals("SELF_REGISTRATION_DISABLED", refused.getErrorCode());
        verify(verification, never()).spend(anyString(), anyString(), anyString());
        verify(provisioning, never()).provision(anyString(), anyMap(), any(), any(), any());
    }

    @Test
    void whenReviewIsSwitchedOnTheSignUpGoesToTheWorkflowInsteadOfBeingApproved() {
        useSettings(new SelfRegistrationProperties(true, true, true, false, 10, true, 18));
        when(verification.spend(anyString(), anyString(), anyString())).thenReturn(true);
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-1");

        SubmissionResponse response = service.submit(TYPE, "s1");

        assertEquals(SubmissionStatus.UNDER_REVIEW, response.getStatus());
        verify(provisioning, never()).provision(anyString(), anyMap(), any(), any(), any());
    }

    @Test
    void anotherTypeKeepsItsOwnReviewSettingAndNeverNeedsAToken() {
        entity.setTypeCode("DRIVER");
        entity.setAnswers("{\"fullName\":\"Ravi\",\"mobile\":\"+919876543210\",\"email\":\"ravi@example.com\"}");
        OnboardingSchemaEntity driverSchema = new OnboardingSchemaEntity();
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(new ArrayList<>());
        when(schemas.getVersionOrThrow("DRIVER", 1)).thenReturn(driverSchema);
        when(schemas.readDefinition(driverSchema)).thenReturn(definition);
        OnboardingTypeEntity driver = new OnboardingTypeEntity();
        driver.setCode("DRIVER");
        driver.setRequiresReview(true);
        when(types.findByCode("DRIVER")).thenReturn(Optional.of(driver));
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-9");

        SubmissionResponse response = service.submit("DRIVER", "s1");

        assertEquals(SubmissionStatus.UNDER_REVIEW, response.getStatus());
        verify(verification, never()).spend(anyString(), anyString(), anyString());
        assertTrue(response.getAnswers().containsKey("fullName"));
        verify(answerStore, times(1)).save(anyString(), eq("DRIVER"), anyInt(), anyMap(), any());
    }
}
