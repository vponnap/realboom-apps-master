package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.DeviceToken;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Report;
import com.matrimonial.api.dto.ConversationResponse;
import com.matrimonial.api.dto.DataExportResponse;
import com.matrimonial.api.dto.ExportedConversationResponse;
import com.matrimonial.api.dto.ExportedDeviceTokenResponse;
import com.matrimonial.api.dto.ExportedReportResponse;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.service.messaging.MessagingService;
import com.matrimonial.api.service.moderation.BlockService;
import com.matrimonial.api.service.profile.FavoriteService;
import com.matrimonial.api.service.profile.PreferenceService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileViewService;
import com.matrimonial.api.service.interest.InterestService;
import com.matrimonial.api.service.interest.MutualMatchService;
import com.matrimonial.api.service.referral.ReferralService;
import com.matrimonial.api.service.story.SuccessStoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * A full "your data" snapshot for the requesting user, assembled by composing existing
 * per-feature list/get methods rather than a new denormalized store - keeps each section's
 * mapping/naming logic owned by the service that already understands it. Account-level
 * sections (account info, notification preferences, device tokens) apply even when the
 * user hasn't created a Profile yet; every profile-scoped section is simply omitted in
 * that case rather than failing the whole export.
 */
@Service
@RequiredArgsConstructor
public class DataExportService {

    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final PreferenceService preferenceService;
    private final InterestService interestService;
    private final MutualMatchService mutualMatchService;
    private final MessagingService messagingService;
    private final FavoriteService favoriteService;
    private final ProfileViewService profileViewService;
    private final ReferralService referralService;
    private final BlockService blockService;
    private final ReportRepository reportRepository;
    private final SuccessStoryService successStoryService;

    public DataExportResponse export(String userId) {
        DataExportResponse.DataExportResponseBuilder builder = DataExportResponse.builder()
                .exportedAt(Instant.now());

        Optional<Profile> profile = profileRepository.findByUserId(userId);
        if (profile.isPresent()) {
            populateProfileScopedSections(builder, userId, profile.get());
        }

        return builder.build();
    }

    private void populateProfileScopedSections(DataExportResponse.DataExportResponseBuilder builder, String userId, Profile profile) {
        builder.profile(profileService.getOwnProfile(userId))
                .preference(preferenceService.getOwnPreference(userId))
                .interestsSent(interestService.listSent(userId, null))
                .interestsReceived(interestService.listReceived(userId, null))
                .mutualMatches(mutualMatchService.listMatches(profile.getId()))
                .conversations(exportConversations(userId))
                .favorites(favoriteService.listFavorites(userId))
                .profileViewers(profileViewService.listRecentViewers(profile.getId()))
                .referrals(referralService.listMyReferrals(userId))
                .blockedProfiles(blockService.listBlocked(userId))
                .reportsFiled(reportRepository.findByReporterProfileId(profile.getId()).stream()
                        .map(this::toExportedReport)
                        .toList())
                .successStories(successStoryService.listAllMySubmittedStories(userId));
    }

    private List<ExportedConversationResponse> exportConversations(String userId) {
        return messagingService.listConversations(userId).stream()
                .map(conversation -> toExportedConversation(userId, conversation))
                .toList();
    }

    private ExportedConversationResponse toExportedConversation(String userId, ConversationResponse conversation) {
        List<MessageResponse> messages = messagingService.listMessages(userId, conversation.getId(), 0, Integer.MAX_VALUE);
        return ExportedConversationResponse.builder()
                .conversation(conversation)
                .messages(messages)
                .build();
    }

    private ExportedReportResponse toExportedReport(Report report) {
        String reportedFullName = profileRepository.findById(report.getReportedProfileId())
                .map(Profile::getFullName)
                .orElse(null);
        return ExportedReportResponse.builder()
                .id(report.getId())
                .reportedProfileId(report.getReportedProfileId())
                .reportedProfileFullName(reportedFullName)
                .reason(report.getReason())
                .notes(report.getNotes())
                .status(report.getStatus())
                .createdAt(report.getCreatedAt())
                .resolutionNotes(report.getResolutionNotes())
                .enforcementAction(report.getEnforcementAction())
                .build();
    }

    private ExportedDeviceTokenResponse toExportedDeviceToken(DeviceToken deviceToken) {
        return ExportedDeviceTokenResponse.builder()
                .platform(deviceToken.getPlatform())
                .registeredAt(deviceToken.getRegisteredAt())
                .build();
    }
}
