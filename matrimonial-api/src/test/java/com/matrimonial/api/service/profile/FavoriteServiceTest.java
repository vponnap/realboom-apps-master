package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Favorite;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.FavoriteProfileResponse;
import com.matrimonial.api.exception.InvalidFavoriteException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.FavoriteRepository;
import com.matrimonial.api.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceTest {

    @Mock
    private FavoriteRepository favoriteRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    private FavoriteService favoriteService;

    @BeforeEach
    void setUp() {
        favoriteService = new FavoriteService(favoriteRepository, profileRepository, profileService, profileVisibilityService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private Profile profile(String id, String name) {
        return Profile.builder().id(id).fullName(name).reviewStatus(DomainEnums.ReviewStatus.APPROVED).build();
    }

    @Test
    void favoriteProfileRejectsSelfFavorite() {
        Profile viewer = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);

        assertThatThrownBy(() -> favoriteService.favoriteProfile("user-1", "profile-1"))
                .isInstanceOf(InvalidFavoriteException.class);

        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void favoriteProfileRejectsWhenTargetMissing() {
        Profile viewer = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> favoriteService.favoriteProfile("user-1", "profile-missing"))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void favoriteProfileRejectsWhenTargetNotApproved() {
        Profile viewer = profile("profile-1", "Alice");
        Profile target = Profile.builder().id("profile-2").fullName("Bob")
                .reviewStatus(DomainEnums.ReviewStatus.PENDING_REVIEW).build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> favoriteService.favoriteProfile("user-1", "profile-2"))
                .isInstanceOf(ProfileNotFoundException.class);

        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void favoriteProfileRejectsWhenBlocked() {
        Profile viewer = profile("profile-1", "Alice");
        Profile target = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(target));
        when(profileVisibilityService.isBlocked("profile-1", "profile-2")).thenReturn(true);

        assertThatThrownBy(() -> favoriteService.favoriteProfile("user-1", "profile-2"))
                .isInstanceOf(ProfileNotFoundException.class);

        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void favoriteProfileSavesWhenValid() {
        Profile viewer = profile("profile-1", "Alice");
        Profile target = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(target));
        when(favoriteRepository.existsByProfileIdAndFavoritedProfileId("profile-1", "profile-2")).thenReturn(false);

        favoriteService.favoriteProfile("user-1", "profile-2");

        verify(favoriteRepository).save(any(Favorite.class));
    }

    @Test
    void favoriteProfileIsIdempotentWhenAlreadyFavorited() {
        Profile viewer = profile("profile-1", "Alice");
        Profile target = profile("profile-2", "Bob");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(target));
        when(favoriteRepository.existsByProfileIdAndFavoritedProfileId("profile-1", "profile-2")).thenReturn(true);

        favoriteService.favoriteProfile("user-1", "profile-2");

        verify(favoriteRepository, never()).save(any());
    }

    @Test
    void unfavoriteProfileDeletesByPair() {
        Profile viewer = profile("profile-1", "Alice");
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);

        favoriteService.unfavoriteProfile("user-1", "profile-2");

        verify(favoriteRepository).deleteByProfileIdAndFavoritedProfileId("profile-1", "profile-2");
    }

    @Test
    void listFavoritesResolvesFullNames() {
        Profile viewer = profile("profile-1", "Alice");
        Profile favorited = profile("profile-2", "Bob");
        Favorite favorite = Favorite.builder().id("fav-1").profileId("profile-1").favoritedProfileId("profile-2")
                .createdAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(favoriteRepository.findByProfileId("profile-1")).thenReturn(List.of(favorite));
        when(profileRepository.findById("profile-2")).thenReturn(Optional.of(favorited));

        List<FavoriteProfileResponse> result = favoriteService.listFavorites("user-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getProfileId()).isEqualTo("profile-2");
        assertThat(result.get(0).getFullName()).isEqualTo("Bob");
    }
}
