package com.matrimonial.api.service.story;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.SuccessStory;
import com.matrimonial.api.dto.SubmitSuccessStoryRequest;
import com.matrimonial.api.dto.SuccessStoryResponse;
import com.matrimonial.api.exception.InvalidSuccessStoryException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.SuccessStoryRepository;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuccessStoryServiceTest {

    @Mock
    private SuccessStoryRepository successStoryRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private OpsNotificationService opsNotificationService;

    @InjectMocks
    private SuccessStoryService successStoryService;

    private Profile submitter;
    private Profile partner;

    private void stubProfiles() {
        submitter = Profile.builder().id("profile-1").fullName("Submitter").build();
        partner = Profile.builder().id("profile-2").fullName("Partner").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(submitter);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(partner));
    }

    @Test
    void submitStoryRejectsSelfSubmission() {
        submitter = Profile.builder().id("profile-1").fullName("Submitter").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(submitter);

        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-1");
        request.setTitle("Our story");
        request.setStory("We met here");

        assertThatThrownBy(() -> successStoryService.submitStory("user-1", request))
                .isInstanceOf(InvalidSuccessStoryException.class);
    }

    @Test
    void submitStoryRejectsUnknownPartnerProfile() {
        submitter = Profile.builder().id("profile-1").fullName("Submitter").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(submitter);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.empty());

        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-2");
        request.setTitle("Our story");
        request.setStory("We met here");

        assertThatThrownBy(() -> successStoryService.submitStory("user-1", request))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void submitStoryRejectsNonMutualMatch() {
        stubProfiles();
        when(profileVisibilityService.isMutualMatch("profile-1", "profile-2")).thenReturn(false);

        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-2");
        request.setTitle("Our story");
        request.setStory("We met here");

        assertThatThrownBy(() -> successStoryService.submitStory("user-1", request))
                .isInstanceOf(InvalidSuccessStoryException.class);
    }

    @Test
    void submitStorySavesPendingReviewOnMutualMatch() {
        stubProfiles();
        when(profileVisibilityService.isMutualMatch("profile-1", "profile-2")).thenReturn(true);
        when(successStoryRepository.save(any(SuccessStory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SubmitSuccessStoryRequest request = new SubmitSuccessStoryRequest();
        request.setPartnerProfileId("profile-2");
        request.setTitle("Our story");
        request.setStory("We met here");

        SuccessStoryResponse response = successStoryService.submitStory("user-1", request);

        assertThat(response.getStatus()).isEqualTo(DomainEnums.ReviewStatus.PENDING_REVIEW);
        assertThat(response.getSubmitterProfileId()).isEqualTo("profile-1");
        assertThat(response.getSubmitterFullName()).isEqualTo("Submitter");
        assertThat(response.getPartnerProfileId()).isEqualTo("profile-2");
        assertThat(response.getPartnerFullName()).isEqualTo("Partner");
    }

    @Test
    void listApprovedStoriesReturnsOnlyRequestedPage() {
        SuccessStory story1 = SuccessStory.builder().id("story-1").submitterProfileId("profile-1")
                .partnerProfileId("profile-2").status(DomainEnums.ReviewStatus.APPROVED).build();
        when(successStoryRepository.findByStatus(eq(DomainEnums.ReviewStatus.APPROVED), any(PageRequest.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(story1)));
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(Profile.builder().id("profile-1").fullName("Submitter").build()));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").fullName("Partner").build()));

        List<SuccessStoryResponse> page = successStoryService.listApprovedStories(PageRequest.of(0, 1)).getContent();

        assertThat(page).hasSize(1);
        assertThat(page.get(0).getId()).isEqualTo("story-1");
    }

    @Test
    void listMySubmittedStoriesReturnsOnlyOwnSubmissions() {
        stubProfiles();
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(submitter));
        SuccessStory story = SuccessStory.builder().id("story-1").submitterProfileId("profile-1")
                .partnerProfileId("profile-2").status(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(successStoryRepository.findBySubmitterProfileId("profile-1")).thenReturn(List.of(story));

        List<SuccessStoryResponse> mine = successStoryService.listMySubmittedStories("user-1", PageRequest.of(0, 20)).getContent();

        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).getId()).isEqualTo("story-1");
        assertThat(mine.get(0).getSubmitterFullName()).isEqualTo("Submitter");
    }
}
