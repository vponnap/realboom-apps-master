package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.PagedResponse;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
import com.rider.onboardingservice.integration.provisioning.ProvisioningException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Create, patch, submit (validation, auto-approve, review), decisions, retry and listing of submissions. */
class OnboardingSubmissionServiceFlowTest {

    private OnboardingSubmissionRepository repository;
    private OnboardingSchemaService schemas;
    private OnboardingTypeRepository types;
    private WorkflowServiceClient workflow;
    private AccountProvisioningService provisioning;
    private ApplicantNotifier notifier;
    private SubmissionAnswerStore answerStore;
    private OnboardingSubmissionService service;
    private OnboardingSubmissionEntity entity;
    private OnboardingSchemaDefinition definition;
    private OnboardingTypeEntity type;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        schemas = mock(OnboardingSchemaService.class);
        types = mock(OnboardingTypeRepository.class);
        workflow = mock(WorkflowServiceClient.class);
        provisioning = mock(AccountProvisioningService.class);
        notifier = mock(ApplicantNotifier.class);
        answerStore = mock(SubmissionAnswerStore.class);
        service = new OnboardingSubmissionService(repository, schemas, types, workflow, provisioning,
                new ObjectMapper(), notifier, answerStore, BuiltInAnswerRules.withDefaults());
        ReflectionTestUtils.setField(service, "selfUrl", "http://self");
        ReflectionTestUtils.setField(service, "answerVariableKeys", "vehicle");

        entity = new OnboardingSubmissionEntity();
        entity.setId("s1");
        entity.setTypeCode("DRIVER");
        entity.setSchemaVersion(2);
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        entity.setAnswers(withContact("{}"));
        when(repository.findById("s1")).thenReturn(Optional.of(entity));
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(i -> i.getArgument(0));

        definition = new OnboardingSchemaDefinition();
        OnboardingSchemaEntity schemaEntity = new OnboardingSchemaEntity();
        when(schemas.getVersionOrThrow("DRIVER", 2)).thenReturn(schemaEntity);
        when(schemas.readDefinition(schemaEntity)).thenAnswer(i -> definition);

        type = new OnboardingTypeEntity();
        type.setCode("DRIVER");
        when(types.findByCode("DRIVER")).thenReturn(Optional.of(type));
    }

    /** Email and mobile are mandatory on every form; adds a valid pair unless the test sets its own. */
    private static String withContact(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> answers = new java.util.HashMap<>(mapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
            answers.putIfAbsent("mobile", "+919876543210");
            answers.putIfAbsent("email", "a@b.co");
            return mapper.writeValueAsString(answers);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Object> contactAnd(String key, Object value) {
        return Map.of(key, value, "mobile", "+919876543210", "email", "a@b.co");
    }

    private static SchemaField field(String key, FieldType t, boolean required) {
        SchemaField f = new SchemaField();
        f.setKey(key);
        f.setType(t);
        f.setRequired(required);
        return f;
    }

    private void fields(SchemaField... fs) {
        SchemaStep step = new SchemaStep();
        step.setFields(new ArrayList<>(List.of(fs)));
        definition.setSteps(new ArrayList<>(List.of(step)));
    }

    private String rejectionAfterSubmit() {
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        SubmissionResponse r = service.submit("DRIVER", "s1");
        assertEquals(SubmissionStatus.REJECTED, r.getStatus());
        return r.getRejectionReason();
    }

    @Test
    void missingEmailOrMobileRejectsEvenWhenTheFormDoesNotAskForThem() {
        fields(field("name", FieldType.TEXT, true));
        entity.setAnswers("{\"name\":\"Asha\"}");
        String reason = rejectionAfterSubmit();
        assertTrue(reason.contains("Mobile Number: is required"), reason);
        assertTrue(reason.contains("Email Address: is required"), reason);
        verifyNoInteractions(workflow);
    }

    @Test
    void anOptionalEmailOrMobileFieldIsStillRequired() {
        fields(field("mobile", FieldType.PHONE, false), field("email", FieldType.EMAIL, false));
        entity.setAnswers("{\"email\":\" \"}");
        String reason = rejectionAfterSubmit();
        assertTrue(reason.contains("mobile: is required"), reason);
        assertTrue(reason.contains("email: is required"), reason);
    }

    @Test
    void createPinsThePublishedVersionAndStartsInProgress() {
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        schema.setVersion(4);
        when(schemas.getActivePublishedEntity("DRIVER")).thenReturn(schema);
        when(repository.nextReferenceNumber()).thenReturn(9L);

        SubmissionResponse r = service.create("DRIVER", "u1");

        assertEquals(4, r.getSchemaVersion());
        assertEquals(SubmissionStatus.IN_PROGRESS, r.getStatus());
        assertTrue(r.getReference().startsWith("DRV-") && r.getReference().endsWith("-000009"));
        assertEquals("u1", r.getSubjectId());
        assertTrue(r.getAnswers().isEmpty());
        assertTrue(r.getPreviousWorkflowInstanceIds().isEmpty());
    }

    @Test
    void patchMergesAnswersButADraftIsNotMirroredIntoTheAnswerStore() {
        entity.setAnswers("{\"a\":\"1\"}");
        SubmissionResponse r = service.patchAnswers("DRIVER", "s1", Map.of("b", "2"));

        assertEquals(Map.of("a", "1", "b", "2"), r.getAnswers());
        verifyNoInteractions(answerStore);
    }

    @Test
    void submitMirrorsTheCompleteAnswersOnceValidationPasses() {
        fields(field("name", FieldType.TEXT, true));
        entity.setAnswers(withContact("{\"name\":\"Asha\"}"));
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-1");

        service.submit("DRIVER", "s1");

        verify(answerStore).save("s1", "DRIVER", 2, contactAnd("name", "Asha"), definition);
    }

    @Test
    void aResubmitAfterCorrectionMirrorsTheCorrectedAnswersAgain() {
        fields(field("name", FieldType.TEXT, true));
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-1", "inst-2");
        entity.setAnswers(withContact("{\"name\":\"Asha\"}"));
        service.submit("DRIVER", "s1");

        entity.setStatus(SubmissionStatus.NEEDS_CORRECTION);
        service.patchAnswers("DRIVER", "s1", Map.of("name", "Asha K"));
        service.submit("DRIVER", "s1");

        verify(answerStore).save("s1", "DRIVER", 2, contactAnd("name", "Asha"), definition);
        verify(answerStore).save("s1", "DRIVER", 2, contactAnd("name", "Asha K"), definition);
        verify(answerStore, times(2)).save(anyString(), anyString(), anyInt(), anyMap(), any());
    }

    @Test
    void patchWithNullPartialKeepsAnswersAndEmptyStoredAnswersAreTreatedAsEmpty() {
        entity.setAnswers(null);
        assertTrue(service.patchAnswers("DRIVER", "s1", null).getAnswers().isEmpty());
    }

    @Test
    void patchOfAnotherTypesSubmissionIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.patchAnswers("CUSTOMER", "s1", Map.of()));
        assertThrows(NotFoundException.class, () -> service.getOwnedSubmissionResponse("CUSTOMER", "s1"));
        assertEquals("s1", service.getOwnedSubmissionResponse("DRIVER", "s1").getId());
    }

    @Test
    void unknownSubmissionIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.getById("nope"));
    }

    @Test
    void corruptStoredAnswersFailCleanly() {
        entity.setAnswers("{not json");
        assertThrows(OnboardingException.class, () -> service.getOwnedSubmissionResponse("DRIVER", "s1"));
    }

    @Test
    void missingRequiredFieldRejectsWithoutStartingReview() {
        SchemaField name = field("name", FieldType.TEXT, true);
        name.setLabel("Full name");
        fields(name, field("note", FieldType.TEXT, false));
        entity.setAnswers(withContact("{\"name\":\"  \"}"));

        assertEquals("Full name: is required", rejectionAfterSubmit());
        verify(workflow, never()).startReview(anyString(), anyString(), anyString(), anyString(), anyMap());
        verifyNoInteractions(answerStore);
    }

    @Test
    void definitionWithoutStepsOrFieldsPasses() {
        type.setRequiresReview(false);
        definition.setSteps(null);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenReturn("u9");
        assertEquals(SubmissionStatus.APPROVED, service.submit("DRIVER", "s1").getStatus());

        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        SchemaStep noFields = new SchemaStep();
        noFields.setFields(null);
        definition.setSteps(List.of(noFields));
        assertEquals(SubmissionStatus.APPROVED, service.submit("DRIVER", "s1").getStatus());
    }

    @Test
    void emailAndPhoneAreCheckedWithBuiltInOrCustomPatterns() {
        SchemaField email = field("email", FieldType.EMAIL, true);
        SchemaField phone = field("phone", FieldType.PHONE, true);
        fields(email, phone);
        entity.setAnswers(withContact("{\"email\":\"bad\",\"phone\":\"12345\"}"));
        String reason = rejectionAfterSubmit();
        assertTrue(reason.contains("email: must be a valid email address"));
        assertTrue(reason.contains("phone: must be a valid phone number"));

        email.setPattern("^x@y\\.z$");
        email.setPatternErrorMessage("Use the company mailbox");
        phone.setPattern("\\d{3}");
        entity.setAnswers(withContact("{\"email\":\"a@b.co\",\"phone\":\"123\"}"));
        assertEquals("email: Use the company mailbox", rejectionAfterSubmit());
    }

    @Test
    void textPatternAndLengthRules() {
        SchemaField f = field("code", FieldType.TEXT, true);
        f.setPattern("[A-Z]+");
        f.setMinLength(2);
        f.setMaxLength(4);
        fields(f);

        entity.setAnswers(withContact("{\"code\":\"abc\"}"));
        assertEquals("code: does not match the required format", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"code\":\"A\"}"));
        assertEquals("code: must be at least 2 characters", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"code\":\"ABCDE\"}"));
        assertEquals("code: must be at most 4 characters", rejectionAfterSubmit());
    }

    @Test
    void anInvalidAdminPatternFailsLoudly() {
        SchemaField f = field("code", FieldType.TEXT, true);
        f.setPattern("[");
        fields(f);
        entity.setAnswers(withContact("{\"code\":\"x\"}"));
        assertThrows(OnboardingException.class, () -> service.submit("DRIVER", "s1"));
    }

    @Test
    void numberAndCurrencyRules() {
        SchemaField n = field("age", FieldType.NUMBER, true);
        n.setMinValue(18.0);
        n.setMaxValue(65.5);
        SchemaField c = field("fee", FieldType.CURRENCY, false);
        fields(n, c);

        entity.setAnswers(withContact("{\"age\":\"abc\"}"));
        assertEquals("age: must be a valid number", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"age\":17}"));
        assertEquals("age: must be at least 18", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"age\":70}"));
        assertEquals("age: must be at most 65.5", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"age\":30,\"fee\":\"1.234\"}"));
        assertEquals("fee: must be a valid amount", rejectionAfterSubmit());
        entity.setAnswers(withContact("{\"age\":30,\"fee\":\"x\"}"));
        assertEquals("fee: must be a valid amount", rejectionAfterSubmit());
    }

    @Test
    void typesWithoutFormatRulesAcceptAnyPresentValue() {
        type.setRequiresReview(false);
        fields(field("dob", FieldType.DATE, true), field("agree", FieldType.CHECKBOX, true));
        entity.setAnswers(withContact("{\"dob\":\"x\",\"agree\":true}"));
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenReturn("u1");
        assertEquals(SubmissionStatus.APPROVED, service.submit("DRIVER", "s1").getStatus());
    }

    @Test
    void typeWithoutReviewIsAutoApprovedAndProvisioned() {
        type.setRequiresReview(false);
        fields(field("name", FieldType.TEXT, true));
        entity.setAnswers(withContact("{\"name\":\"A\"}"));
        entity.setSubjectId("old");
        // the submission's organization is handed to provisioning, so the account becomes a member of it
        entity.setTenantId("org-a");
        when(provisioning.provision("DRIVER", contactAnd("name", "A"), "old", "org-a", null)).thenReturn("uam-1");

        SubmissionResponse r = service.submit("DRIVER", "s1");

        assertEquals(SubmissionStatus.APPROVED, r.getStatus());
        assertEquals("uam-1", r.getSubjectId());
        verify(notifier).approved(entity);
        verify(workflow, never()).startReview(anyString(), anyString(), anyString(), anyString(), anyMap());
    }

    @Test
    void provisioningFailureLeavesAccountCreationFailedAndKeepsUserIdOfPartialSuccess() {
        type.setRequiresReview(false);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenThrow(new ProfileCreationException("uam-5", "profile down"));

        SubmissionResponse r = service.submit("DRIVER", "s1");

        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, r.getStatus());
        assertEquals("uam-5", r.getSubjectId());
        assertEquals("profile down", r.getRejectionReason());
        verify(notifier, never()).approved(any());

        org.mockito.Mockito.doThrow(new ProvisioningException("uam down")).when(provisioning).provision(any(), anyMap(), any(), any(), any());
        entity.setSubjectId(null);
        SubmissionResponse again = service.retryProvisioning("s1");
        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, again.getStatus());
        assertNull(again.getSubjectId());
    }

    @Test
    void submitStartsAReviewWithDefaultOrNamedProcessAndChainsEarlierInstances() {
        entity.setAnswers(withContact("{\"vehicle\":\"SUV\"}"));
        entity.setReference("DRV-1");
        entity.setWorkflowInstanceId("old-1");
        entity.setPreviousWorkflowInstanceIds("old-0");
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-2");

        SubmissionResponse r = service.submit("DRIVER", "s1");

        assertEquals(SubmissionStatus.UNDER_REVIEW, r.getStatus());
        assertEquals("inst-2", r.getWorkflowInstanceId());
        assertEquals(List.of("old-0", "old-1"), r.getPreviousWorkflowInstanceIds());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> vars = ArgumentCaptor.forClass(Map.class);
        verify(workflow).startReview(anyString(), eq("s1"), eq(OnboardingConstants.DEFAULT_REVIEW_PROCESS_KEY),
                eq("http://self" + OnboardingConstants.WORKFLOW_CALLBACK_PATH), vars.capture());
        assertEquals("DRV-1", vars.getValue().get("reference"));
        assertEquals("SUV", vars.getValue().get("answer_vehicle"));
        verify(notifier).received(entity);

        entity.setStatus(SubmissionStatus.NEEDS_CORRECTION);
        type.setWorkflowProcessKey("  custom-review ");
        service.submit("DRIVER", "s1");
        verify(workflow).startReview(anyString(), eq("s1"), eq("custom-review"), anyString(), anyMap());
        assertEquals("old-0,old-1,inst-2", entity.getPreviousWorkflowInstanceIds());
    }

    @Test
    void submitForUnknownTypeIsNotFound() {
        when(types.findByCode("DRIVER")).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.submit("DRIVER", "s1"));
    }

    @Test
    void markReturnedSetsReasonAndNotifies() {
        service.markReturned("s1", "blurry");
        assertEquals(SubmissionStatus.NEEDS_CORRECTION, entity.getStatus());
        assertEquals("blurry", entity.getReturnReason());
        verify(notifier).returned(entity, "blurry");
    }

    @Test
    void approvedDecisionProvisionsAndRejectedDecisionNotifies() {
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenReturn("u1");
        service.applyWorkflowDecision("s1", "approved", null);
        assertEquals(SubmissionStatus.APPROVED, entity.getStatus());

        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        service.applyWorkflowDecision("s1", null, "REJECTED", "no licence");
        assertEquals(SubmissionStatus.REJECTED, entity.getStatus());
        assertEquals("no licence", entity.getRejectionReason());
        verify(notifier).rejected(entity, "no licence");
    }

    @Test
    void rejectedWithoutReasonKeepsNoReasonAndUnknownDecisionChangesNothing() {
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        service.applyWorkflowDecision("s1", "i", "REJECTED", " ");
        assertNull(entity.getRejectionReason());

        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        service.applyWorkflowDecision("s1", "i", "MAYBE", null);
        assertEquals(SubmissionStatus.UNDER_REVIEW, entity.getStatus());
    }

    @Test
    void repeatedOrContradictingDecisionsAreIgnored() {
        entity.setStatus(SubmissionStatus.APPROVED);
        service.applyWorkflowDecision("s1", "APPROVED", null);
        service.applyWorkflowDecision("s1", "REJECTED", "late");
        entity.setStatus(SubmissionStatus.REJECTED);
        service.applyWorkflowDecision("s1", "REJECTED", "again");
        service.applyWorkflowDecision("s1", "APPROVED", null);
        verify(repository, never()).save(any());
        verify(provisioning, never()).provision(any(), anyMap(), any(), any(), any());
    }

    @Test
    void decisionFromAnEarlierReviewRoundOrUnknownSubmissionIsIgnored() {
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setWorkflowInstanceId("cur");
        entity.setPreviousWorkflowInstanceIds("old-a,old-b");
        service.applyWorkflowDecision("s1", "old-b", "APPROVED", null);
        service.applyWorkflowDecision("missing", "x", "APPROVED", null);
        assertEquals(SubmissionStatus.UNDER_REVIEW, entity.getStatus());
        verify(repository, never()).save(any());

        service.applyWorkflowDecision("s1", "cur", "MAYBE", null);
        verify(repository).save(entity);
    }

    @Test
    void retryAfterAProfileFailureReusesTheExistingAccountInsteadOfCreatingAnother() {
        type.setRequiresReview(false);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenThrow(new ProfileCreationException("uam-5", "profile rejected"));
        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, service.submit("DRIVER", "s1").getStatus());
        assertEquals("uam-5", entity.getSubjectId());

        org.mockito.Mockito.reset(provisioning);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenReturn("uam-5");
        SubmissionResponse retried = service.retryProvisioning("s1");

        assertEquals(SubmissionStatus.APPROVED, retried.getStatus());
        // the stored account id is handed back, so provisioning finds the login and only creates the missing profile
        verify(provisioning).provision(any(), anyMap(), org.mockito.ArgumentMatchers.eq("uam-5"), any(), any());
    }

    @Test
    void retryProvisioningOnlyForFailedOrApproved() {
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        assertThrows(ConflictException.class, () -> service.retryProvisioning("s1"));

        entity.setStatus(SubmissionStatus.ACCOUNT_CREATION_FAILED);
        when(provisioning.provision(any(), anyMap(), any(), any(), any())).thenReturn("u2");
        assertEquals(SubmissionStatus.APPROVED, service.retryProvisioning("s1").getStatus());

        // already approved: retry must not tell the applicant again
        service.retryProvisioning("s1");
        verify(notifier).approved(entity);
    }

    @Test
    void listingValidatesStatusCapsPageSizeAndPassesFiltersNormalised() {
        entity.setTenantId("t1");
        Page<OnboardingSubmissionEntity> page = new PageImpl<>(List.of(entity));
        when(repository.search(anyString(), anyString(), anyString(), anyBoolean(), any(), any(Pageable.class))).thenReturn(page);

        PagedResponse<SubmissionResponse> r = service.listSubmissions(" driver ", " under_review ", " bob ", -3, 500);

        assertEquals(1, r.getItems().size());
        assertEquals(1, r.getTotalElements());
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).search(eq("DRIVER"), eq("UNDER_REVIEW"), eq("bob"), eq(true), any(), p.capture());
        assertEquals(100, p.getValue().getPageSize());
        assertEquals(0, p.getValue().getPageNumber());

        service.listSubmissions(null, null, null, 2, 0);
        verify(repository).search(eq(""), eq(""), eq(""), eq(true), any(),
                argThat(x -> x.getPageSize() == 1 && x.getPageNumber() == 2));

        assertThrows(OnboardingException.class, () -> service.listSubmissions(null, "bogus", null, 0, 10));
    }

    // ---- built-in rules: person names and a driver's date of birth (hold for forms published before them) ----

    private static final java.time.Clock TODAY_2026_11_08 = java.time.Clock.fixed(
            java.time.Instant.parse("2026-11-08T10:00:00Z"), java.time.ZoneOffset.UTC);

    private void useRules(int driverMinAgeYears) {
        service = new OnboardingSubmissionService(repository, schemas, types, workflow, provisioning,
                new ObjectMapper(), notifier, answerStore, new BuiltInAnswerRules(TODAY_2026_11_08, driverMinAgeYears));
        ReflectionTestUtils.setField(service, "selfUrl", "http://self");
        ReflectionTestUtils.setField(service, "answerVariableKeys", "");
    }

    private SubmissionResponse submitWith(String json) {
        entity.setStatus(SubmissionStatus.IN_PROGRESS);
        entity.setAnswers(withContact(json));
        when(workflow.startReview(anyString(), anyString(), anyString(), anyString(), anyMap())).thenReturn("inst-1");
        return service.submit("DRIVER", "s1");
    }

    private static SchemaField labelled(String key, String label, FieldType type) {
        SchemaField f = field(key, type, true);
        f.setLabel(label);
        return f;
    }

    @Test
    void aNameFieldWithoutAPatternStillRejectsDigits() {
        fields(labelled("fullName", "Full Name", FieldType.TEXT), labelled("accountHolderName", "Account Holder Name", FieldType.TEXT));

        SubmissionResponse r = submitWith("{\"fullName\":\"Ravi123\",\"accountHolderName\":\"R4vi\"}");

        assertEquals(SubmissionStatus.REJECTED, r.getStatus());
        assertTrue(r.getRejectionReason().contains(
                "Full Name: may contain only letters, spaces, '.', apostrophe and hyphen."), r.getRejectionReason());
        assertTrue(r.getRejectionReason().contains("Account Holder Name: may contain only letters"), r.getRejectionReason());
        verifyNoInteractions(workflow);
    }

    @Test
    void namesInIndianScriptsAndWithPunctuationPass() {
        fields(labelled("fullName", "Full Name", FieldType.TEXT));
        for (String name : new String[] {"राम कुमार", "முருகன்", "O'Brien", "Jean-Luc", "A. Kumar"}) {
            SubmissionResponse r = submitWith("{\"fullName\":\"" + name + "\"}");
            assertTrue(r.getStatus() != SubmissionStatus.REJECTED, name + " -> " + r.getRejectionReason());
        }
    }

    @Test
    void anAdminPatternOnANameFieldWinsOverTheBuiltInRule() {
        SchemaField name = labelled("fullName", "Full Name", FieldType.TEXT);
        name.setPattern("^[A-Za-z0-9 ]+$");
        fields(name, labelled("nickname", "Nickname", FieldType.TEXT));

        SubmissionResponse r = submitWith("{\"fullName\":\"Ravi 2\",\"nickname\":\"R2\"}");

        assertTrue(r.getStatus() != SubmissionStatus.REJECTED, r.getRejectionReason());
    }

    @Test
    void aDriverWhoTurns18TodayIsAccepted() {
        useRules(18);
        fields(labelled("dateOfBirth", "Date of Birth", FieldType.DATE));

        SubmissionResponse r = submitWith("{\"dateOfBirth\":\"2008-11-08\"}");

        assertTrue(r.getStatus() != SubmissionStatus.REJECTED, r.getRejectionReason());
    }

    @Test
    void aDriverOneDayShortOf18IsRejectedNamingTheField() {
        useRules(18);
        fields(labelled("dateOfBirth", "Date of Birth", FieldType.DATE));

        SubmissionResponse r = submitWith("{\"dateOfBirth\":\"2008-11-09\"}");

        assertEquals(SubmissionStatus.REJECTED, r.getStatus());
        assertEquals("Date of Birth: you must be at least 18 years old to register as a driver.", r.getRejectionReason());
        verifyNoInteractions(workflow, provisioning);
    }

    @Test
    void aDateOfBirthInTheFutureOrNotADateIsRejected() {
        useRules(18);
        fields(labelled("dateOfBirth", "Date of Birth", FieldType.DATE));

        assertEquals("Date of Birth: cannot be in the future.", submitWith("{\"dateOfBirth\":\"2026-11-09\"}").getRejectionReason());
        assertEquals("Date of Birth: must be a valid date (YYYY-MM-DD).", submitWith("{\"dateOfBirth\":\"17/05/1990\"}").getRejectionReason());
    }

    @Test
    void theMinimumAgeComesFromTheProperty() {
        useRules(21);
        fields(labelled("dateOfBirth", "Date of Birth", FieldType.DATE));

        assertEquals("Date of Birth: you must be at least 21 years old to register as a driver.",
                submitWith("{\"dateOfBirth\":\"2008-11-08\"}").getRejectionReason());
        assertTrue(submitWith("{\"dateOfBirth\":\"2005-11-08\"}").getStatus() != SubmissionStatus.REJECTED);
    }
}
