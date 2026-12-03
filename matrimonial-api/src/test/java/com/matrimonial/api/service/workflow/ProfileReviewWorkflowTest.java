package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.ops.ProfileReviewService;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Starting the profile-review flow and applying its decision. */
class ProfileReviewWorkflowTest {

    private final WorkflowClient client = mock(WorkflowClient.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final ProfileReviewService reviews = mock(ProfileReviewService.class);
    private final ProfileReviewDecisionHandler handler = new ProfileReviewDecisionHandler(profiles, reviews);

    private ProfileReviewFlow flow(boolean enabled) {
        WorkflowProperties properties = new WorkflowProperties();
        properties.setEnabled(enabled);
        return new ProfileReviewFlow(properties, client);
    }

    private static Profile profile(DomainEnums.ReviewStatus status) {
        Profile profile = new Profile();
        profile.setId("p-1");
        profile.setReviewStatus(status);
        return profile;
    }

    private static WorkflowDecision decision(String outcome, Map<String, Object> variables) {
        return new WorkflowDecision("i-1", WorkflowConstants.SUBJECT_PROFILE_REVIEW, "p-1", outcome, variables);
    }

    // ---- starting -------------------------------------------------------------------------

    @Test
    void whenSwitchedOffNothingIsStarted() {
        assertThat(flow(false).submit("p-1")).isFalse();
        verifyNoInteractions(client);
    }

    @Test
    void whenOnItOpensATicketForTheProfile() {
        when(client.start(eq("matrimony-profile-review"), eq("PROFILE_REVIEW"), eq("p-1"), anyMap())).thenReturn("i-1");

        assertThat(flow(true).submit("p-1")).isTrue();
    }

    @Test
    void aWorkflowOutageNeverBlocksProfileCreation() {
        when(client.start(any(), any(), any(), any())).thenThrow(
                new DownstreamUnavailableException("workflow", DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException()));

        assertThat(flow(true).submit("p-1")).isFalse();
    }

    // ---- applying -------------------------------------------------------------------------

    @Test
    void anApprovalApprovesTheWaitingProfileAsTheReviewerWhoDecided() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(profile(DomainEnums.ReviewStatus.PENDING_REVIEW)));

        handler.apply(decision("APPROVED", Map.of("decidedBy", "mod-7", "reason", "looks good")));

        ArgumentCaptor<ReviewDecisionRequest> request = ArgumentCaptor.forClass(ReviewDecisionRequest.class);
        verify(reviews).approve(eq("mod-7"), eq("p-1"), request.capture());
        assertThat(request.getValue().getNotes()).isEqualTo("looks good");
    }

    @Test
    void aRejectionWithoutAReasonStillGetsOneSoItIsNotRefused() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(profile(DomainEnums.ReviewStatus.PENDING_REVIEW)));

        handler.apply(decision("REJECTED", null));

        ArgumentCaptor<ReviewDecisionRequest> request = ArgumentCaptor.forClass(ReviewDecisionRequest.class);
        verify(reviews).reject(eq("workflow"), eq("p-1"), request.capture());
        assertThat(request.getValue().getNotes()).isEqualTo(WorkflowConstants.DEFAULT_REJECTION_REASON);
    }

    @Test
    void aProfileAlreadyDecidedOrMissingIsLeftAloneSoRepeatedDeliveryIsHarmless() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(profile(DomainEnums.ReviewStatus.APPROVED)));
        handler.apply(decision("REJECTED", Map.of()));

        when(profiles.findById("gone")).thenReturn(Optional.empty());
        handler.apply(new WorkflowDecision("i-2", "PROFILE_REVIEW", "gone", "APPROVED", null));

        verify(reviews, never()).approve(any(), any(), any());
        verify(reviews, never()).reject(any(), any(), any());
    }

    @Test
    void anUnknownOutcomeChangesNothing() {
        when(profiles.findById("p-1")).thenReturn(Optional.of(profile(DomainEnums.ReviewStatus.PENDING_REVIEW)));

        handler.apply(decision("MAYBE", Map.of()));

        verify(reviews, never()).approve(any(), any(), any());
        verify(reviews, never()).reject(any(), any(), any());
    }
}
