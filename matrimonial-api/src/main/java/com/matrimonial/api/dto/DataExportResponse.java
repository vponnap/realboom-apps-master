package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * A full snapshot of everything the requesting user has stored in the system, assembled
 * from existing per-feature repositories/services rather than a new denormalized store.
 * Sections that don't apply (e.g. no profile created yet) come back null/empty rather
 * than failing the whole export.
 */
@Data
@Builder
public class DataExportResponse {
    private Instant exportedAt;

    private AccountSelfResponse account;
    private ProfileResponse profile;
    private PreferenceResponse preference;
    private NotificationPreferenceResponse notificationPreference;

    private List<InterestResponse> interestsSent;
    private List<InterestResponse> interestsReceived;
    private List<MutualMatchResponse> mutualMatches;
    private List<ExportedConversationResponse> conversations;
    private List<FavoriteProfileResponse> favorites;
    private List<ProfileViewerResponse> profileViewers;
    private List<ReferredUserResponse> referrals;
    private List<BlockedProfileResponse> blockedProfiles;
    private List<ExportedReportResponse> reportsFiled;
    private List<SuccessStoryResponse> successStories;
    private List<ExportedDeviceTokenResponse> deviceTokens;
}
