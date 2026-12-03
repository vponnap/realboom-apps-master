package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.DeviceToken;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.dto.AccountSelfResponse;
import com.matrimonial.api.dto.ConversationResponse;
import com.matrimonial.api.dto.DataExportResponse;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.dto.NotificationPreferenceResponse;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.service.interest.InterestService;
import com.matrimonial.api.service.interest.MutualMatchService;
import com.matrimonial.api.service.messaging.MessagingService;
import com.matrimonial.api.service.moderation.BlockService;
import com.matrimonial.api.service.profile.FavoriteService;
import com.matrimonial.api.service.profile.PreferenceService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileViewService;
import com.matrimonial.api.service.referral.ReferralService;
import com.matrimonial.api.service.story.SuccessStoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataExportServiceTest {


    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private PreferenceService preferenceService;


    @Mock
    private InterestService interestService;

    @Mock
    private MutualMatchService mutualMatchService;

    @Mock
    private MessagingService messagingService;

    @Mock
    private FavoriteService favoriteService;

    @Mock
    private ProfileViewService profileViewService;

    @Mock
    private ReferralService referralService;

    @Mock
    private BlockService blockService;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private SuccessStoryService successStoryService;


    private DataExportService dataExportService;

    @BeforeEach
    void setUp() {
        dataExportService = new DataExportService(profileRepository, profileService, preferenceService, interestService, mutualMatchService, messagingService, favoriteService,
                profileViewService, referralService, blockService, reportRepository, successStoryService);
    }

    @Test
    void exportWithoutAProfileHasNoProfileScopedSections() {
        when(profileRepository.findByUserId("user-1")).thenReturn(Optional.empty());

        DataExportResponse response = dataExportService.export("user-1");

        assertThat(response.getProfile()).isNull();
        assertThat(response.getInterestsSent()).isNull();
        assertThat(response.getMutualMatches()).isNull();
        verify(interestService, never()).listSent(any(), any());
        verify(mutualMatchService, never()).listMatches(any());
    }

    @Test
    void exportIncludesAllProfileScopedSectionsWhenProfileExists() {
        Profile profile = Profile.builder().id("profile-1").userId("user-1").fullName("Alice").build();

        when(profileRepository.findByUserId("user-1")).thenReturn(Optional.of(profile));

        when(profileService.getOwnProfile("user-1")).thenReturn(ProfileResponse.builder().id("profile-1").build());
        when(preferenceService.getOwnPreference("user-1")).thenReturn(PreferenceResponse.builder().build());
        when(interestService.listSent("user-1", null)).thenReturn(List.of());
        when(interestService.listReceived("user-1", null)).thenReturn(List.of());
        when(mutualMatchService.listMatches("profile-1")).thenReturn(List.of());
        when(messagingService.listConversations("user-1")).thenReturn(List.of(
                ConversationResponse.builder().id("conv-1").otherProfileId("profile-2").build()));
        when(messagingService.listMessages(eq("user-1"), eq("conv-1"), eq(0), eq(Integer.MAX_VALUE))).thenReturn(
                List.of(MessageResponse.builder().id("msg-1").content("hi").build()));
        when(favoriteService.listFavorites("user-1")).thenReturn(List.of());
        when(profileViewService.listRecentViewers("profile-1")).thenReturn(List.of());
        when(referralService.listMyReferrals("user-1")).thenReturn(List.of());
        when(blockService.listBlocked("user-1")).thenReturn(List.of());
        when(reportRepository.findByReporterProfileId("profile-1")).thenReturn(List.of(
                Report.builder().id("report-1").reportedProfileId("profile-2").reason(DomainEnums.ReportReason.HARASSMENT)
                        .status(DomainEnums.ReportStatus.PENDING).createdAt(Instant.now()).build()));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(Profile.builder().id("profile-2").fullName("Bob").build()));
        when(successStoryService.listAllMySubmittedStories("user-1")).thenReturn(List.of());

        DataExportResponse response = dataExportService.export("user-1");

        assertThat(response.getProfile().getId()).isEqualTo("profile-1");
        assertThat(response.getConversations()).hasSize(1);
        assertThat(response.getConversations().get(0).getMessages()).hasSize(1);
        assertThat(response.getReportsFiled()).hasSize(1);
        assertThat(response.getReportsFiled().get(0).getReportedProfileFullName()).isEqualTo("Bob");
    }
}
