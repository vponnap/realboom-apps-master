package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileReview;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.exception.InvalidReviewDecisionException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileReviewServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileReviewRepository profileReviewRepository;

    @Mock
    private AuditLogService auditLogService;

    private ProfileReviewService profileReviewService;

    @BeforeEach
    void setUp() {
        profileReviewService = new ProfileReviewService(profileRepository, profileReviewRepository, auditLogService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    @Test
    void reviewQueueDefaultsToPendingReview() {
        when(profileRepository.search(any(ProfileSearchCriteria.class), any())).thenReturn(new PageImpl<>(List.of()));

        profileReviewService.reviewQueue(null, PageRequest.of(0, 20));

        ArgumentCaptor<ProfileSearchCriteria> captor = ArgumentCaptor.forClass(ProfileSearchCriteria.class);
        verify(profileRepository).search(captor.capture(), any());
        assertThat(captor.getValue().getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.PENDING_REVIEW);
    }

    @Test
    void reviewQueueHonorsExplicitStatus() {
        when(profileRepository.search(any(ProfileSearchCriteria.class), any())).thenReturn(new PageImpl<>(List.of()));

        profileReviewService.reviewQueue(DomainEnums.ReviewStatus.REJECTED, PageRequest.of(0, 20));

        ArgumentCaptor<ProfileSearchCriteria> captor = ArgumentCaptor.forClass(ProfileSearchCriteria.class);
        verify(profileRepository).search(captor.capture(), any());
        assertThat(captor.getValue().getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.REJECTED);
    }

    @Test
    void approveSetsApprovedAndRecordsAudit() {
        Profile profile = Profile.builder().id("profile-1").fullName("Alice")
                .reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewDecisionRequest request = new ReviewDecisionRequest();
        request.setNotes("Looks good");

        ProfileResponse response = profileReviewService.approve("ops-user-1", "profile-1", request);

        assertThat(response.getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.APPROVED);

        ArgumentCaptor<ProfileReview> reviewCaptor = ArgumentCaptor.forClass(ProfileReview.class);
        verify(profileReviewRepository).save(reviewCaptor.capture());
        assertThat(reviewCaptor.getValue().getStatus()).isEqualTo(DomainEnums.ReviewStatus.APPROVED);
        assertThat(reviewCaptor.getValue().getReviewerUserId()).isEqualTo("ops-user-1");
        assertThat(reviewCaptor.getValue().getNotes()).isEqualTo("Looks good");

        verify(auditLogService).record("ops-user-1", DomainEnums.AuditAction.PROFILE_APPROVED,
                DomainEnums.AuditEntityType.PROFILE, "profile-1", "Looks good");
    }

    @Test
    void rejectRequiresNotes() {
        ReviewDecisionRequest request = new ReviewDecisionRequest();

        assertThatThrownBy(() -> profileReviewService.reject("ops-user-1", "profile-1", request))
                .isInstanceOf(InvalidReviewDecisionException.class);

        verify(profileRepository, never()).save(any());
        verify(profileReviewRepository, never()).save(any());
        verify(auditLogService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void rejectSetsRejectedWhenNotesProvided() {
        Profile profile = Profile.builder().id("profile-1").fullName("Alice")
                .reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewDecisionRequest request = new ReviewDecisionRequest();
        request.setNotes("Photo doesn't match description");

        ProfileResponse response = profileReviewService.reject("ops-user-1", "profile-1", request);

        assertThat(response.getReviewStatus()).isEqualTo(DomainEnums.ReviewStatus.REJECTED);
    }

    @Test
    void getProfileThrowsWhenMissing() {
        when(profileRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileReviewService.getProfile("missing"))
                .isInstanceOf(ProfileNotFoundException.class);
    }
}
