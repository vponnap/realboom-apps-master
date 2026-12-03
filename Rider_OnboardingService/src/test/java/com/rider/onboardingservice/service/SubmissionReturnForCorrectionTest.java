package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.repository.OnboardingSubmissionRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A reviewer sends a submission back; the applicant corrects it; and nobody edits a submission under review. */
class SubmissionReturnForCorrectionTest {

    private OnboardingSubmissionRepository repository;
    private WorkflowServiceClient workflow;
    private OnboardingSubmissionService submissions;
    private OnboardingReviewService reviews;
    private OnboardingSubmissionEntity entity;
    private ApplicantNotifier applicantNotifier;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSubmissionRepository.class);
        workflow = mock(WorkflowServiceClient.class);
        applicantNotifier = mock(ApplicantNotifier.class);
        submissions = new OnboardingSubmissionService(repository, mock(OnboardingSchemaService.class),
                mock(OnboardingTypeRepository.class), workflow, mock(AccountProvisioningService.class), new ObjectMapper(), applicantNotifier,
                mock(com.rider.onboardingservice.answers.SubmissionAnswerStore.class), BuiltInAnswerRules.withDefaults());
        reviews = new OnboardingReviewService(workflow, submissions);

        entity = new OnboardingSubmissionEntity();
        entity.setId("sub-1");
        entity.setTypeCode("DRIVER");
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setAnswers("{}");
        entity.setWorkflowInstanceId("inst-1");
        when(repository.findById("sub-1")).thenReturn(Optional.of(entity));
        when(repository.save(any(OnboardingSubmissionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void returningAReviewEndsItAtWorkflowAndAsksTheApplicantToFixIt() {
        reviews.returnForCorrection("sub-1", "  Licence photo is blurry ", "admin-7", "reviewer-token");

        verify(workflow).returnInstance("inst-1", "Licence photo is blurry", "admin-7", "reviewer-token");
        assertEquals(SubmissionStatus.NEEDS_CORRECTION, entity.getStatus());
        assertEquals("Licence photo is blurry", entity.getReturnReason());
        verify(applicantNotifier).returned(entity, "Licence photo is blurry");
    }

    @Test
    void aReasonIsRequiredAndOnlyAReviewInProgressCanBeReturned() {
        assertThrows(OnboardingException.class, () -> reviews.returnForCorrection("sub-1", "   ", "admin-7", null));
        assertThrows(OnboardingException.class, () -> reviews.returnForCorrection("sub-1", null, "admin-7", null));

        entity.setStatus(SubmissionStatus.APPROVED);
        assertThrows(ConflictException.class, () -> reviews.returnForCorrection("sub-1", "fix it", "admin-7", null));
        verify(workflow, never()).returnInstance(anyString(), anyString(), any(), any());
    }

    @Test
    void ifWorkflowRefusesTheSubmissionStaysUnderReview() {
        doThrow(new WorkflowIntegrationException("Unable to return the review: not allowed"))
                .when(workflow).returnInstance(eq("inst-1"), anyString(), any(), any());

        assertThrows(WorkflowIntegrationException.class, () -> reviews.returnForCorrection("sub-1", "fix it", "admin-7", "t"));

        assertEquals(SubmissionStatus.UNDER_REVIEW, entity.getStatus());
        assertNull(entity.getReturnReason());
    }

    @Test
    void theApplicantCanEditAfterAReturnButNotWhileUnderReview() {
        assertThrows(ConflictException.class, () -> submissions.patchAnswers("DRIVER", "sub-1", Map.of("fullName", "A")));
        assertThrows(ConflictException.class, () -> submissions.submit("DRIVER", "sub-1"));

        reviews.returnForCorrection("sub-1", "fix it", "admin-7", null);
        submissions.patchAnswers("DRIVER", "sub-1", Map.of("fullName", "A"));

        entity.setStatus(SubmissionStatus.APPROVED);
        assertThrows(ConflictException.class, () -> submissions.patchAnswers("DRIVER", "sub-1", Map.of("fullName", "B")));
    }
}
