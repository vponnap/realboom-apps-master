package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.SuccessStoryNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuccessStoryReviewServiceTest {

    @Mock
    private SuccessStoryRepository successStoryRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    @org.junit.jupiter.api.BeforeEach
    void allowAllOrganizations() {
        org.mockito.Mockito.lenient().when(organizationVisibility.callerCanSeeProfileId(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.lenient().when(organizationVisibility.keepVisible(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @InjectMocks
    private SuccessStoryReviewService successStoryReviewService;

    @Test
    void reviewQueueDefaultsToPendingReview() {
        SuccessStory story = SuccessStory.builder().id("story-1").submitterProfileId("profile-1")
                .partnerProfileId("profile-2").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(successStoryRepository.findByStatus(eq(DomainEnums.ReviewStatus.PENDING_REVIEW), any(PageRequest.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(story)));

        List<SuccessStoryResponse> queue = successStoryReviewService.reviewQueue(null, PageRequest.of(0, 20)).getContent();

        assertThat(queue).hasSize(1);
        assertThat(queue.get(0).getId()).isEqualTo("story-1");
    }

    @Test
    void rejectRequiresNotes() {
        ReviewDecisionRequest request = new ReviewDecisionRequest();

        assertThatThrownBy(() -> successStoryReviewService.reject("ops-1", "story-1", request))
                .isInstanceOf(InvalidReviewDecisionException.class);
    }

    @Test
    void rejectThrowsWhenStoryMissing() {
        when(successStoryRepository.findById("story-1")).thenReturn(Optional.empty());
        ReviewDecisionRequest request = new ReviewDecisionRequest();
        request.setNotes("Doesn't look genuine");

        assertThatThrownBy(() -> successStoryReviewService.reject("ops-1", "story-1", request))
                .isInstanceOf(SuccessStoryNotFoundException.class);
    }

    @Test
    void approveUpdatesStatusAndReviewMetadata() {
        SuccessStory story = SuccessStory.builder().id("story-1").submitterProfileId("profile-1")
                .partnerProfileId("profile-2").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(successStoryRepository.findById("story-1")).thenReturn(Optional.of(story));
        when(successStoryRepository.save(any(SuccessStory.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").fullName("Submitter").build()));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").fullName("Partner").build()));

        SuccessStoryResponse response = successStoryReviewService.approve("ops-1", "story-1", new ReviewDecisionRequest());

        assertThat(response.getStatus()).isEqualTo(DomainEnums.ReviewStatus.APPROVED);
        assertThat(response.getReviewerUserId()).isEqualTo("ops-1");
        assertThat(response.getReviewedAt()).isNotNull();

        verify(auditLogService).record("ops-1", DomainEnums.AuditAction.SUCCESS_STORY_APPROVED,
                DomainEnums.AuditEntityType.SUCCESS_STORY, "story-1", null);
    }
}
