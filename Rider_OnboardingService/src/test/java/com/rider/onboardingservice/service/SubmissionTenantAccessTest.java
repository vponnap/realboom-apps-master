package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.security.AuthPrincipal;
import com.rider.onboardingservice.security.TenantAccessConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Submissions are stamped with the caller's organization and other organizations' submissions are not reachable. */
class SubmissionTenantAccessTest {

    private OnboardingSubmissionRepository repository;
    private OnboardingSubmissionService submissions;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        OnboardingSchemaService schemas = mock(OnboardingSchemaService.class);
        submissions = new OnboardingSubmissionService(repository, schemas, mock(OnboardingTypeRepository.class),
                mock(WorkflowServiceClient.class), mock(AccountProvisioningService.class), new ObjectMapper(),
                mock(ApplicantNotifier.class), mock(com.rider.onboardingservice.answers.SubmissionAnswerStore.class), BuiltInAnswerRules.withDefaults());
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.nextReferenceNumber()).thenReturn(1L);
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        schema.setVersion(1);
        when(schemas.getActivePublishedEntity(anyString())).thenReturn(schema);
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void callerIs(String attribute, AuthPrincipal principal) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(attribute, principal);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private OnboardingSubmissionEntity stored(String id, String tenantId) {
        OnboardingSubmissionEntity entity = new OnboardingSubmissionEntity();
        entity.setId(id);
        entity.setTypeCode("DRIVER");
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setAnswers("{}");
        entity.setTenantId(tenantId);
        when(repository.findById(id)).thenReturn(Optional.of(entity));
        return entity;
    }

    private void emptyListing() {
        when(repository.search(anyString(), anyString(), anyString(), anyBoolean(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
    }

    @Test
    void createStampsTheCallersOrganization() {
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u", "ADMIN", "org-a"));

        SubmissionResponse created = submissions.create("DRIVER", null);

        assertEquals("org-a", created.getTenantId());
    }

    @Test
    void createWithAResolvedOrganizationStampsItEvenForAnAnonymousApplicant() {
        assertEquals("org-chosen", submissions.create("DRIVER", null, "org-chosen").getTenantId());
    }

    @Test
    void createWithoutACallerStoresNull() {
        assertNull(submissions.create("DRIVER", null).getTenantId());
        assertNull(submissions.create("DRIVER", null, "org-a").getFranchiseId());
    }

    @Test
    void createKeepsTheCheckedFranchiseWithTheOrganization() {
        SubmissionResponse created = submissions.create("DRIVER", null, "org-a", "f-1");

        assertEquals("org-a", created.getTenantId());
        assertEquals("f-1", created.getFranchiseId());
    }

    @Test
    void anotherOrganizationsSubmissionIsNotFound() {
        stored("s1", "org-b");
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u", "ADMIN", "org-a"));

        assertThrows(NotFoundException.class, () -> submissions.getById("s1"));
        assertThrows(NotFoundException.class, () -> submissions.retryProvisioning("s1"));
    }

    @Test
    void ownAndLegacySubmissionsAreReachable() {
        stored("own", "org-a");
        stored("legacy", null);
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u", "ADMIN", "org-a"));

        assertEquals("own", submissions.getById("own").getId());
        assertEquals("legacy", submissions.getById("legacy").getId());
    }

    @Test
    void userWithoutOrganizationReachesOnlyLegacy() {
        stored("s1", "org-a");
        stored("legacy", null);
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u", "ADMIN"));

        assertThrows(NotFoundException.class, () -> submissions.getById("s1"));
        assertEquals("legacy", submissions.getById("legacy").getId());
    }

    @Test
    void internalCallerReachesAnyOrganization() {
        stored("s1", "org-b");
        callerIs(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("workflow", "SERVICE"));

        assertEquals("s1", submissions.getById("s1").getId());
    }

    @Test
    void workflowDecisionForAnotherOrganizationIsIgnoredWhenTheServiceActsForOne() {
        OnboardingSubmissionEntity other = stored("s1", "org-b");
        callerIs(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("workflow", "SERVICE", "org-a"));

        submissions.applyWorkflowDecision("s1", "i", "REJECTED", "no");

        assertEquals(SubmissionStatus.UNDER_REVIEW, other.getStatus());
        verify(repository, never()).save(any());
    }

    @Test
    void listPassesTheCallersScopeToTheQuery() {
        emptyListing();
        callerIs(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u", "ADMIN", "org-a"));

        submissions.listSubmissions(null, null, null, 0, 20);

        verify(repository).search(eq(""), eq(""), eq(""), eq(false), eq("org-a"), any(Pageable.class));
    }

    @Test
    void listByAnInternalCallerIsUnrestricted() {
        emptyListing();
        callerIs(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal("workflow", "SERVICE"));

        submissions.listSubmissions(null, null, null, 0, 20);

        verify(repository).search(eq(""), eq(""), eq(""), eq(true), any(), any(Pageable.class));
    }

    @Test
    void organizationSurvivesTheMappingToTheResponse() {
        OnboardingSubmissionEntity entity = stored("s1", "org-a");
        assertEquals("org-a", submissions.toResponse(entity).getTenantId());
        entity.setTenantId(null);
        assertNull(submissions.toResponse(entity).getTenantId());
    }
}
