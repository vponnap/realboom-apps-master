package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.RecordSubmissionRequest;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Recording a signup completed elsewhere: stored as APPROVED with the answers mirrored to the answer store, idempotent per
 * type/account/organization, organizations kept apart, and nothing started, provisioned or sent.
 */
class SubmissionRecordServiceTest {

    private static final String TYPE = "MATRIMONY_AGENT_MEMBER";
    private static final Instant NOW = Instant.parse("2026-10-25T10:15:30Z");

    /** An in-memory repository so the organization filter of the lookup is exercised for real. */
    private final List<OnboardingSubmissionEntity> rows = new ArrayList<>();
    private OnboardingSubmissionRepository repository;
    private OnboardingTypeRepository types;
    private OnboardingSchemaService schemas;
    private SubmissionAnswerStore answerStore;
    private WorkflowServiceClient workflow;
    private AccountProvisioningService provisioning;
    private ApplicantNotifier notifier;
    private SubmissionRecordService service;
    private OnboardingTypeEntity type;
    private final OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(inv -> {
            OnboardingSubmissionEntity e = inv.getArgument(0);
            rows.removeIf(r -> r.getId().equals(e.getId()));
            rows.add(e);
            return e;
        });
        when(repository.findByTypeCodeAndSubjectIdAndTenantId(anyString(), anyString(), any())).thenAnswer(inv -> rows.stream()
                .filter(r -> r.getTypeCode().equals(inv.getArgument(0)) && r.getSubjectId().equals(inv.getArgument(1))
                        && Objects.equals(r.getTenantId(), inv.getArgument(2)))
                .findFirst());
        when(repository.findById(anyString())).thenAnswer(inv -> rows.stream()
                .filter(r -> r.getId().equals(inv.getArgument(0))).findFirst());
        when(repository.nextReferenceNumber()).thenReturn(7L, 8L, 9L);

        types = mock(OnboardingTypeRepository.class);
        type = new OnboardingTypeEntity();
        type.setCode(TYPE);
        type.setActive(true);
        type.setRequiresReview(false);
        when(types.findByCode(TYPE)).thenReturn(Optional.of(type));

        schemas = mock(OnboardingSchemaService.class);
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        schema.setVersion(3);
        when(schemas.getActivePublishedEntity(TYPE)).thenReturn(schema);
        when(schemas.getVersionOrThrow(TYPE, 3)).thenReturn(schema);
        when(schemas.readDefinition(schema)).thenReturn(definition);

        answerStore = mock(SubmissionAnswerStore.class);
        workflow = mock(WorkflowServiceClient.class);
        provisioning = mock(AccountProvisioningService.class);
        notifier = mock(ApplicantNotifier.class);
        ObjectMapper mapper = new ObjectMapper();
        OnboardingSubmissionService submissions = new OnboardingSubmissionService(repository, schemas, types, workflow,
                provisioning, mapper, notifier, answerStore, BuiltInAnswerRules.withDefaults());
        service = new SubmissionRecordService(repository, types, schemas, submissions, answerStore, mapper,
                Clock.fixed(NOW, ZoneOffset.UTC));
        actAs("org-a");
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void actAs(String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE,
                new AuthPrincipal("matrimonial-api", TenantAccessConstants.SERVICE_ROLE, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static RecordSubmissionRequest request(Map<String, Object> answers) {
        return new RecordSubmissionRequest(TYPE, "user-1", answers, "AGENT");
    }

    @Test
    void recordsANewApprovedSubmissionAndMirrorsTheAnswers() {
        RecordedSubmission recorded = service.record(request(Map.of("email", "a@example.com", "fullName", "Asha Rao")));

        assertTrue(recorded.created());
        assertEquals(SubmissionStatus.APPROVED, recorded.submission().getStatus());
        assertEquals("user-1", recorded.submission().getSubjectId());
        assertEquals("org-a", recorded.submission().getTenantId());
        assertEquals(3, recorded.submission().getSchemaVersion());
        assertEquals("MAT-2026-000007", recorded.submission().getReference());
        assertEquals("Asha Rao", recorded.submission().getAnswers().get("fullName"));
        assertEquals(NOW, recorded.submission().getCreatedAt());
        assertNull(recorded.submission().getWorkflowInstanceId());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> answers = ArgumentCaptor.forClass(Map.class);
        verify(answerStore).save(eq(recorded.submission().getId()), eq(TYPE), eq(3), answers.capture(), eq(definition));
        assertEquals(Map.of("email", "a@example.com", "fullName", "Asha Rao"), answers.getValue());
    }

    @Test
    void startsNoWorkflowProvisionsNothingAndNotifiesNoOne() {
        service.record(request(Map.of("email", "a@example.com")));
        service.record(request(Map.of("email", "a@example.com")));

        verifyNoInteractions(workflow, provisioning, notifier);
    }

    @Test
    void recordingAgainUpdatesTheSameSubmissionAndMergesAnswers() {
        RecordedSubmission first = service.record(request(Map.of("email", "a@example.com", "city", "Pune")));
        RecordedSubmission second = service.record(request(Map.of("city", "Mumbai")));

        assertFalse(second.created());
        assertEquals(first.submission().getId(), second.submission().getId());
        assertEquals(first.submission().getReference(), second.submission().getReference());
        assertEquals(1, rows.size());
        assertEquals(Map.of("email", "a@example.com", "city", "Mumbai"), second.submission().getAnswers());
        verify(repository, org.mockito.Mockito.times(1)).nextReferenceNumber();
    }

    @Test
    void anEarlierFailedSubmissionIsCompletedAsApproved() {
        OnboardingSubmissionEntity failed = existing(SubmissionStatus.ACCOUNT_CREATION_FAILED);
        failed.setRejectionReason("not provisioned from here");

        RecordedSubmission recorded = service.record(request(Map.of("email", "b@example.com")));

        assertFalse(recorded.created());
        assertEquals(SubmissionStatus.APPROVED, recorded.submission().getStatus());
        assertNull(recorded.submission().getRejectionReason());
        assertEquals("b@example.com", recorded.submission().getAnswers().get("email"));
        assertEquals("old", recorded.submission().getAnswers().get("kept"));
    }

    @Test
    void aSubmissionUnderReviewIsNotOverwritten() {
        existing(SubmissionStatus.UNDER_REVIEW);

        assertThrows(ConflictException.class, () -> service.record(request(Map.of("email", "b@example.com"))));
        verify(repository, never()).save(any());
        verifyNoInteractions(answerStore);
    }

    @Test
    void organizationsAreKeptApart() {
        RecordedSubmission inA = service.record(request(Map.of("email", "a@example.com")));
        actAs("org-b");
        RecordedSubmission inB = service.record(request(Map.of("email", "a@example.com")));

        assertTrue(inB.created(), "org B must not see or update org A's record");
        assertNotEquals(inA.submission().getId(), inB.submission().getId());
        assertEquals("org-b", inB.submission().getTenantId());
        assertEquals("org-a", rows.get(0).getTenantId());
        // org B can reach its own record by id, but not org A's
        OnboardingSubmissionService reader = new OnboardingSubmissionService(repository, schemas, types, workflow,
                provisioning, new ObjectMapper(), notifier, answerStore, BuiltInAnswerRules.withDefaults());
        assertEquals("org-b", reader.getById(inB.submission().getId()).getTenantId());
        assertThrows(NotFoundException.class, () -> reader.getById(inA.submission().getId()));
    }

    @Test
    void theOrganizationComesFromTheCallerNeverTheBody() {
        RequestContextHolder.resetRequestAttributes();
        actAs(null);

        RecordedSubmission recorded = service.record(request(new HashMap<>(Map.of("tenantId", "org-z"))));

        assertNull(recorded.submission().getTenantId());
    }

    @Test
    void anUnknownTypeIsNotFound() {
        RecordSubmissionRequest unknown = new RecordSubmissionRequest("nope", "user-1", Map.of(), null);

        assertThrows(NotFoundException.class, () -> service.record(unknown));
        verifyNoInteractions(answerStore);
    }

    @Test
    void anInactiveTypeIsRefused() {
        type.setActive(false);

        assertThrows(OnboardingException.class, () -> service.record(request(Map.of())));
        verify(repository, never()).save(any());
    }

    @Test
    void theTypeCodeAndSubjectAreNormalised() {
        RecordedSubmission recorded = service.record(
                new RecordSubmissionRequest(" matrimony_agent_member ", " user-1 ", Map.of("email", "a@example.com"), null));

        assertEquals(TYPE, recorded.submission().getTypeCode());
        assertEquals("user-1", recorded.submission().getSubjectId());
    }

    private OnboardingSubmissionEntity existing(SubmissionStatus status) {
        OnboardingSubmissionEntity entity = new OnboardingSubmissionEntity();
        entity.setId("existing");
        entity.setTypeCode(TYPE);
        entity.setSchemaVersion(3);
        entity.setSubjectId("user-1");
        entity.setTenantId("org-a");
        entity.setStatus(status);
        entity.setReference("MAT-2026-000001");
        entity.setAnswers("{\"kept\":\"old\",\"email\":\"old@example.com\"}");
        rows.add(entity);
        return entity;
    }
}
