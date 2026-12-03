package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Favorite;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.FavoriteProfileResponse;
import com.matrimonial.api.exception.InvalidFavoriteException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * A lightweight "save for later" bookmark, distinct from Interest (which signals romantic
 * interest to the other party) - favoriting is private to the viewer and never notifies or
 * is visible to the favorited profile.
 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final ProfileVisibilityService profileVisibilityService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public void favoriteProfile(String userId, String targetProfileId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        if (viewer.getId().equals(targetProfileId)) {
            throw new InvalidFavoriteException("You cannot favorite yourself");
        }
        Profile target = profileRepository.findById(targetProfileId).orElseThrow(ProfileNotFoundException::new);
        if (target.getReviewStatus() != DomainEnums.ReviewStatus.APPROVED || !organizationVisibility.canSee(userId, target)) {
            throw new ProfileNotFoundException();
        }
        if (profileVisibilityService.isBlocked(viewer.getId(), targetProfileId)) {
            throw new ProfileNotFoundException();
        }

        if (favoriteRepository.existsByProfileIdAndFavoritedProfileId(viewer.getId(), targetProfileId)) {
            return;
        }

        favoriteRepository.save(Favorite.builder()
                .profileId(viewer.getId())
                .favoritedProfileId(targetProfileId)
                .createdAt(Instant.now())
                .build());
    }

    public void unfavoriteProfile(String userId, String targetProfileId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        favoriteRepository.deleteByProfileIdAndFavoritedProfileId(viewer.getId(), targetProfileId);
    }

    public List<FavoriteProfileResponse> listFavorites(String userId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        return favoriteRepository.findByProfileId(viewer.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Same underlying fetch as listFavorites - a user's own favorites list is bounded by their own activity, not worth a dedicated paginated query. */
    public Page<FavoriteProfileResponse> listFavoritesPage(String userId, Pageable pageable) {
        return InMemoryPaginator.paginate(listFavorites(userId), pageable,
                java.util.Comparator.comparing(FavoriteProfileResponse::getFavoritedAt).reversed());
    }

    private FavoriteProfileResponse toResponse(Favorite favorite) {
        Profile favorited = profileRepository.findById(favorite.getFavoritedProfileId()).orElse(null);
        return FavoriteProfileResponse.builder()
                .profileId(favorite.getFavoritedProfileId())
                .fullName(favorited != null ? favorited.getFullName() : null)
                .favoritedAt(favorite.getCreatedAt())
                .primaryPhotoId(primaryPhotoId(favorited))
                .build();
    }

    /** First photo id, or null when the profile has none. */
    private static String primaryPhotoId(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty()
                ? null
                : profile.getPhotoIds().get(0);
    }
}
