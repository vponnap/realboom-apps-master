package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileView;
import com.matrimonial.api.dto.ProfileViewerResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Has no ProfileService dependency by design - ProfileService calls into this (to record a
 * view after its own visibility/blocking checks pass), so a reverse dependency here would
 * form a cycle. The caller resolves both profile ids itself.
 */
@Service
@RequiredArgsConstructor
public class ProfileViewService {

    private final ProfileViewRepository profileViewRepository;
    private final ProfileRepository profileRepository;

    public void recordView(String viewerProfileId, String viewedProfileId) {
        if (viewerProfileId.equals(viewedProfileId)) {
            return;
        }

        Instant now = Instant.now();
        Optional<ProfileView> existing = profileViewRepository.findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId);
        ProfileView view = existing.orElseGet(() -> ProfileView.builder()
                .viewerProfileId(viewerProfileId)
                .viewedProfileId(viewedProfileId)
                .build());
        view.setViewedAt(now);
        profileViewRepository.save(view);
    }

    public List<ProfileViewerResponse> listRecentViewers(String viewedProfileId) {
        return profileViewRepository.findByViewedProfileIdOrderByViewedAtDesc(viewedProfileId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * A real DB-pushed page (unlike most of this app's per-user lists) - unlike a user's own
     * sent interests/favorites/matches, the number of times a profile has been VIEWED is
     * driven by other people's activity, not the owner's, and a popular profile can rack up
     * views fast.
     */
    public Page<ProfileViewerResponse> listRecentViewersPage(String viewedProfileId, Pageable pageable) {
        return profileViewRepository.findByViewedProfileId(viewedProfileId, pageable).map(this::toResponse);
    }

    private ProfileViewerResponse toResponse(ProfileView view) {
        Profile viewer = profileRepository.findById(view.getViewerProfileId()).orElse(null);
        return ProfileViewerResponse.builder()
                .profileId(view.getViewerProfileId())
                .fullName(viewer != null ? viewer.getFullName() : null)
                .primaryPhotoId(primaryPhotoId(viewer))
                .viewedAt(view.getViewedAt())
                .build();
    }

    /** First photo id, or null when the profile has none - mirrors FavoriteService. */
    private static String primaryPhotoId(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()
                ? null
                : profile.getPhotoIds().get(0);
    }
}
