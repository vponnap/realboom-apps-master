package com.matrimonial.api.service.matchmaking;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.MatchDigestSummaryResponse;
import com.matrimonial.api.dto.MatchResponse;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.interest.MutualMatchService;
import com.matrimonial.api.service.matching.MatchingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchDigestServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private PreferenceRepository preferenceRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MutualMatchService mutualMatchService;

    @Mock
    private MatchingService matchingService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private LocalizationService localizationService;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    private MatchDigestService matchDigestService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(operationalSettingsService.maxProfilesPerDigestRun()).thenReturn(10_000);
        matchDigestService = new MatchDigestService(profileRepository, preferenceRepository, userRepository,
                mutualMatchService, matchingService, notificationService, localizationService, operationalSettingsService, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private Profile profile(String id, String userId) {
        return Profile.builder().id(id).userId(userId).fullName("Someone").build();
    }

    private User activeUser(String id, String email) {
        return User.builder().id(id).email(email).accountStatus(DomainEnums.AccountStatus.ACTIVE)
                .preferredLanguage(DomainEnums.Language.EN).build();
    }

    @Test
    void sendsDigestToEligibleProfileWithMatches() {
        Profile profile = profile("profile-1", "user-1");
        when(profileRepository.search(any(), any())).thenReturn(new PageImpl<>(List.of(profile)));
        when(mutualMatchService.hasActiveMatch("profile-1")).thenReturn(false);
        Preference preference = Preference.builder().profileId("profile-1").minAge(25).maxAge(35).build();
        when(preferenceRepository.findByProfileId("profile-1")).thenReturn(Optional.of(preference));
        when(matchingService.getMatchesForProfile(profile, preference)).thenReturn(
                List.of(MatchResponse.builder().profileId("profile-2").fullName("Match One").build()));
        when(userRepository.findById("user-1")).thenReturn(Optional.of(activeUser("user-1", "someone@example.com")));

        MatchDigestSummaryResponse summary = matchDigestService.sendDigests();

        assertThat(summary.getProfilesConsidered()).isEqualTo(1);
        assertThat(summary.getDigestsSent()).isEqualTo(1);
        verify(notificationService).sendPush(eq("user-1"), eq(DomainEnums.NotificationType.NEW_MATCH), any(), any(), any());
    }

    @Test
    void skipsProfileWithAcceptedInterest() {
        Profile profile = profile("profile-1", "user-1");
        when(profileRepository.search(any(), any())).thenReturn(new PageImpl<>(List.of(profile)));
        when(mutualMatchService.hasActiveMatch("profile-1")).thenReturn(true);

        MatchDigestSummaryResponse summary = matchDigestService.sendDigests();

        assertThat(summary.getDigestsSent()).isEqualTo(0);
        verify(notificationService, never()).sendPush(any(), any(), any(), any(), any());
    }

    @Test
    void skipsProfileWithNoPreference() {
        Profile profile = profile("profile-1", "user-1");
        when(profileRepository.search(any(), any())).thenReturn(new PageImpl<>(List.of(profile)));
        when(mutualMatchService.hasActiveMatch("profile-1")).thenReturn(false);
        when(preferenceRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());

        MatchDigestSummaryResponse summary = matchDigestService.sendDigests();

        assertThat(summary.getDigestsSent()).isEqualTo(0);
    }

    @Test
    void skipsProfileWithNoMatches() {
        Profile profile = profile("profile-1", "user-1");
        when(profileRepository.search(any(), any())).thenReturn(new PageImpl<>(List.of(profile)));
        when(mutualMatchService.hasActiveMatch("profile-1")).thenReturn(false);
        Preference preference = Preference.builder().profileId("profile-1").minAge(25).maxAge(35).build();
        when(preferenceRepository.findByProfileId("profile-1")).thenReturn(Optional.of(preference));
        when(matchingService.getMatchesForProfile(profile, preference)).thenReturn(List.of());

        MatchDigestSummaryResponse summary = matchDigestService.sendDigests();

        assertThat(summary.getDigestsSent()).isEqualTo(0);
    }

    @Test
    void skipsProfileWhenUserNotActive() {
        Profile profile = profile("profile-1", "user-1");
        when(profileRepository.search(any(), any())).thenReturn(new PageImpl<>(List.of(profile)));
        when(mutualMatchService.hasActiveMatch("profile-1")).thenReturn(false);
        Preference preference = Preference.builder().profileId("profile-1").minAge(25).maxAge(35).build();
        when(preferenceRepository.findByProfileId("profile-1")).thenReturn(Optional.of(preference));
        when(matchingService.getMatchesForProfile(profile, preference)).thenReturn(
                List.of(MatchResponse.builder().profileId("profile-2").build()));
        User deactivated = User.builder().id("user-1").email("someone@example.com")
                .accountStatus(DomainEnums.AccountStatus.DEACTIVATED).preferredLanguage(DomainEnums.Language.EN).build();
        when(userRepository.findById("user-1")).thenReturn(Optional.of(deactivated));

        MatchDigestSummaryResponse summary = matchDigestService.sendDigests();

        assertThat(summary.getDigestsSent()).isEqualTo(0);
    }
}
