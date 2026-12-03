package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileView;
import com.matrimonial.api.dto.ProfileViewerResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ProfileViewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileViewServiceTest {

    @Mock
    private ProfileViewRepository profileViewRepository;

    @Mock
    private ProfileRepository profileRepository;

    private ProfileViewService profileViewService;

    @BeforeEach
    void setUp() {
        profileViewService = new ProfileViewService(profileViewRepository, profileRepository);
    }

    @Test
    void recordViewIgnoresSelfViews() {
        profileViewService.recordView("profile-1", "profile-1");

        verify(profileViewRepository, never()).save(any());
    }

    @Test
    void recordViewCreatesNewRowWhenNoneExists() {
        when(profileViewRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.empty());
        when(profileViewRepository.save(any(ProfileView.class))).thenAnswer(inv -> inv.getArgument(0));

        profileViewService.recordView("profile-1", "profile-2");

        ArgumentCaptor<ProfileView> captor = ArgumentCaptor.forClass(ProfileView.class);
        verify(profileViewRepository).save(captor.capture());
        assertThat(captor.getValue().getViewerProfileId()).isEqualTo("profile-1");
        assertThat(captor.getValue().getViewedProfileId()).isEqualTo("profile-2");
        assertThat(captor.getValue().getViewedAt()).isNotNull();
    }

    @Test
    void recordViewRefreshesTimestampOnExistingRowRatherThanInsertingANewOne() {
        Instant originalViewedAt = Instant.now().minusSeconds(3600);
        ProfileView existing = ProfileView.builder().id("view-1").viewerProfileId("profile-1")
                .viewedProfileId("profile-2").viewedAt(originalViewedAt).build();
        when(profileViewRepository.findByViewerProfileIdAndViewedProfileId("profile-1", "profile-2"))
                .thenReturn(Optional.of(existing));
        when(profileViewRepository.save(any(ProfileView.class))).thenAnswer(inv -> inv.getArgument(0));

        profileViewService.recordView("profile-1", "profile-2");

        verify(profileViewRepository, times(1)).save(existing);
        assertThat(existing.getViewedAt()).isAfter(originalViewedAt);
    }

    @Test
    void listRecentViewersResolvesViewerFullNames() {
        ProfileView view = ProfileView.builder().id("view-1").viewerProfileId("profile-1")
                .viewedProfileId("profile-2").viewedAt(Instant.now()).build();
        Profile viewer = Profile.builder().id("profile-1").fullName("Alice").build();

        when(profileViewRepository.findByViewedProfileIdOrderByViewedAtDesc("profile-2")).thenReturn(List.of(view));
        when(profileRepository.findById("profile-1")).thenReturn(Optional.of(viewer));

        List<ProfileViewerResponse> result = profileViewService.listRecentViewers("profile-2");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getProfileId()).isEqualTo("profile-1");
        assertThat(result.get(0).getFullName()).isEqualTo("Alice");
    }
}
