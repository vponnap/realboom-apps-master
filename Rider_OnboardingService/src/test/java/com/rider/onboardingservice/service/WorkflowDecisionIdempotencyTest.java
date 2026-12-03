package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Workflow delivers each decision at least once and retries until it gets a 2xx, so the same decision can arrive
 * several times. Applying it again must change nothing, and a stale or contradicting one must not overturn the outcome.
 */
class WorkflowDecisionIdempotencyTest {

    private OnboardingSubmissionService submissions;
    private AccountProvisioningService provisioning;
    private ApplicantNotifier notifier;
    private OnboardingSubmissionEntity entity;

    @BeforeEach
    void setUp() {
        OnboardingSubmissionRepository repository = mock(OnboardingSubmissionRepository.class);
        provisioning = mock(AccountProvisioningService.class);
        notifier = mock(ApplicantNotifier.class);
        submissions = new OnboardingSubmissionService(repository, mock(OnboardingSchemaService.class),
                mock(OnboardingTypeRepository.class), mock(WorkflowServiceClient.class), provisioning, new ObjectMapper(), notifier,
                mock(com.rider.onboardingservice.answers.SubmissionAnswerStore.class), BuiltInAnswerRules.withDefaults());

        entity = new OnboardingSubmissionEntity();
        entity.setId("sub-1");
        entity.setTypeCode("DRIVER");
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setAnswers("{}");
        entity.setWorkflowInstanceId("inst-2");
        entity.setPreviousWorkflowInstanceIds("inst-1");
        when(repository.findById("sub-1")).thenReturn(Optional.of(entity));
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(provisioning.provision(anyString(), anyMap(), any(), any(), any())).thenReturn("user-9");
    }

    @Test
    void theSameApprovalDeliveredTwiceProvisionsAndNotifiesOnce() {
        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);
        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);

        assertEquals(SubmissionStatus.APPROVED, entity.getStatus());
        assertEquals("user-9", entity.getSubjectId());
        verify(provisioning, times(1)).provision(eq("DRIVER"), anyMap(), any(), any(), any());
        verify(notifier, times(1)).approved(entity);
    }

    @Test
    void aReviewedApprovalProvisionsIntoTheSubmissionsOrganization() {
        entity.setTenantId("org-a");

        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);

        verify(provisioning).provision(eq("DRIVER"), anyMap(), any(), eq("org-a"), any());
    }

    @Test
    void anApprovedDriverIsProvisionedIntoTheSubmissionsFranchise() {
        entity.setTenantId("org-a");
        entity.setFranchiseId("f-1");

        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);

        verify(provisioning).provision(eq("DRIVER"), anyMap(), any(), eq("org-a"), eq("f-1"));
    }

    @Test
    void aFailedFranchiseMembershipKeepsTheAccountAndTheRetryRepeatsIt() {
        entity.setTenantId("org-a");
        entity.setFranchiseId("f-1");
        when(provisioning.provision(anyString(), anyMap(), any(), any(), any()))
                .thenThrow(new com.rider.onboardingservice.integration.provisioning.ProfileCreationException("user-9", "franchise down"));

        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);

        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, entity.getStatus());
        assertEquals("user-9", entity.getSubjectId());
        assertEquals("franchise down", entity.getRejectionReason());

        org.mockito.Mockito.reset(provisioning);
        when(provisioning.provision(anyString(), anyMap(), any(), any(), any())).thenReturn("user-9");
        submissions.retryProvisioning("sub-1");

        verify(provisioning).provision(eq("DRIVER"), anyMap(), eq("user-9"), eq("org-a"), eq("f-1"));
        assertEquals(SubmissionStatus.APPROVED, entity.getStatus());
    }

    @Test
    void aSubmissionWithNoOrganizationProvisionsWithNone() {
        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);

        verify(provisioning).provision(eq("DRIVER"), anyMap(), any(), org.mockito.ArgumentMatchers.isNull(), any());
    }

    @Test
    void theSameRejectionDeliveredTwiceNotifiesOnce() {
        submissions.applyWorkflowDecision("sub-1", "inst-2", "REJECTED", "Blurry photo");
        submissions.applyWorkflowDecision("sub-1", "inst-2", "REJECTED", "Blurry photo");

        assertEquals(SubmissionStatus.REJECTED, entity.getStatus());
        verify(notifier, times(1)).rejected(entity, "Blurry photo");
    }

    @Test
    void aDecisionThatContradictsTheFinalStatusIsIgnored() {
        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);
        submissions.applyWorkflowDecision("sub-1", "inst-2", "REJECTED", "late");

        assertEquals(SubmissionStatus.APPROVED, entity.getStatus());
        verify(notifier, never()).rejected(any(), any());
    }

    @Test
    void aDecisionFromAnEarlierReviewDoesNotTouchTheCurrentOne() {
        submissions.applyWorkflowDecision("sub-1", "inst-1", "REJECTED", "old review");

        assertEquals(SubmissionStatus.UNDER_REVIEW, entity.getStatus());
        verify(notifier, never()).rejected(any(), any());
        verify(provisioning, never()).provision(anyString(), anyMap(), any(), any(), any());
    }

    @Test
    void aFailedProvisioningIsStillRetriedByTheNextDelivery() {
        when(provisioning.provision(anyString(), anyMap(), any(), any(), any()))
                .thenThrow(new com.rider.onboardingservice.integration.provisioning.ProvisioningException("UAM down"))
                .thenReturn("user-9");

        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);
        assertEquals(SubmissionStatus.ACCOUNT_CREATION_FAILED, entity.getStatus());

        submissions.applyWorkflowDecision("sub-1", "inst-2", "APPROVED", null);
        assertEquals(SubmissionStatus.APPROVED, entity.getStatus());
        verify(provisioning, times(2)).provision(eq("DRIVER"), anyMap(), any(), any(), any());
    }
}
