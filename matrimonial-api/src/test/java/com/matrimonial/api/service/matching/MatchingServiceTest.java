package com.matrimonial.api.service.matching;


import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.dto.MatchResponse;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.DismissedSuggestionRepository;
import com.matrimonial.api.repository.PreferenceRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private PreferenceRepository preferenceRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileVisibilityService profileVisibilityService;

    @Mock
    private DismissedSuggestionRepository dismissedSuggestionRepository;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    private MatchingService matchingService;

    @BeforeEach
    void setUp() {
        lenient().when(operationalSettingsService.weightAge()).thenReturn(0.25);
        lenient().when(operationalSettingsService.weightLocation()).thenReturn(0.20);
        lenient().when(operationalSettingsService.weightCommunity()).thenReturn(0.20);
        lenient().when(operationalSettingsService.weightEducationProfession()).thenReturn(0.15);
        lenient().when(operationalSettingsService.weightHeight()).thenReturn(0.10);
        lenient().when(operationalSettingsService.weightMaritalStatus()).thenReturn(0.05);
        lenient().when(operationalSettingsService.weightIncome()).thenReturn(0.05);
        lenient().when(operationalSettingsService.matchTopN()).thenReturn(10);
        lenient().when(operationalSettingsService.matchCandidatePoolSize()).thenReturn(200);
        matchingService = new MatchingService(profileService, preferenceRepository, profileRepository,
                profileVisibilityService, operationalSettingsService, dismissedSuggestionRepository, com.matrimonial.api.service.identity.AllowAllOrganizations.visibility());
    }

    private Profile candidate(String id, int age, String city, String community, String education, String profession) {
        return Profile.builder()
                .id(id).fullName("Candidate " + id).gender(DomainEnums.Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusYears(age))
                .city(city).community(community).education(education).profession(profession)
                .build();
    }

    private Preference basePreference(String profileId) {
        return Preference.builder().profileId(profileId).minAge(18).maxAge(99)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of())
                .preferredMaritalStatuses(List.of())
                .build();
    }

    @Test
    void getMatchesSearchesOppositeGenderWithinPreferenceAgeRange() {
        Profile viewer = Profile.builder().id("profile-viewer").userId("user-1").gender(DomainEnums.Gender.MALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer").minAge(25).maxAge(35)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        matchingService.getMatches("user-1");

        ArgumentCaptor<ProfileSearchCriteria> captor = ArgumentCaptor.forClass(ProfileSearchCriteria.class);
        verify(profileRepository).search(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().getGender()).isEqualTo(DomainEnums.Gender.FEMALE);
        assertThat(captor.getValue().getExcludeProfileId()).isEqualTo("profile-viewer");
    }

    @Test
    void getMatchesReturnsEmptyListWhenNoPreferenceExists() {
        Profile viewer = Profile.builder().id("profile-viewer2").userId("user-2").gender(DomainEnums.Gender.MALE).build();
        when(profileService.findOwnProfileOrThrow("user-2")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer2")).thenReturn(Optional.empty());

        assertThat(matchingService.getMatches("user-2")).isEmpty();
    }

    @Test
    void getMatchesReturnsEmptyListWhenNoProfileExists() {
        when(profileService.findOwnProfileOrThrow("user-8")).thenThrow(new ProfileNotFoundException());

        assertThat(matchingService.getMatches("user-8")).isEmpty();
    }

    @Test
    void candidateNearPreferenceMidpointScoresHigherThanCandidateAtEdge() {
        Profile viewer = Profile.builder().id("profile-viewer3").userId("user-3").gender(DomainEnums.Gender.MALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer3").minAge(20).maxAge(40)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        Profile midpointCandidate = candidate("mid", 30, null, null, null, null);
        Profile edgeCandidate = candidate("edge", 20, null, null, null, null);

        when(profileService.findOwnProfileOrThrow("user-3")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer3")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer3")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(edgeCandidate, midpointCandidate)));

        List<MatchResponse> matches = matchingService.getMatches("user-3");

        assertThat(matches.get(0).getProfileId()).isEqualTo("mid");
        assertThat(matches.get(0).getScore()).isGreaterThan(matches.get(1).getScore());
    }

    @Test
    void noPreferencesSetGivesNeutralScoreForThoseCriteria() {
        Profile viewer = Profile.builder().id("profile-viewer4").userId("user-4").gender(DomainEnums.Gender.FEMALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer4").minAge(null).maxAge(null)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        Profile candidateWithNulls = candidate("solo", 30, null, null, null, null);

        when(profileService.findOwnProfileOrThrow("user-4")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer4")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer4")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(candidateWithNulls)));

        List<MatchResponse> matches = matchingService.getMatches("user-4");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getScore()).isEqualTo(100.0);
    }

    @Test
    void communityMismatchLowersScoreButDoesNotCrashOnMissingFields() {
        Profile viewer = Profile.builder().id("profile-viewer5").userId("user-5").gender(DomainEnums.Gender.FEMALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer5").minAge(18).maxAge(99)
                .preferredCommunities(List.of("Telugu")).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        Profile candidateNoCommunity = candidate("nocomm", 30, null, null, null, null);

        when(profileService.findOwnProfileOrThrow("user-5")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer5")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer5")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(candidateNoCommunity)));

        List<MatchResponse> matches = matchingService.getMatches("user-5");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getScore()).isLessThan(100.0);
    }

    @Test
    void getMatchesReturnsAtMostTopTenSortedByScore() {
        Profile viewer = Profile.builder().id("profile-viewer6").userId("user-6").gender(DomainEnums.Gender.MALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer6").minAge(20).maxAge(40)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        List<Profile> candidates = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            candidates.add(candidate("c" + i, 20 + i, null, null, null, null));
        }

        when(profileService.findOwnProfileOrThrow("user-6")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer6")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer6")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(candidates));

        List<MatchResponse> matches = matchingService.getMatches("user-6");

        assertThat(matches).hasSize(10);
        for (int i = 0; i < matches.size() - 1; i++) {
            assertThat(matches.get(i).getScore()).isGreaterThanOrEqualTo(matches.get(i + 1).getScore());
        }
    }

    @Test
    void candidateWithinHeightRangeScoresHigherThanCandidateOutsideIt() {
        Profile viewer = Profile.builder().id("profile-viewer9").userId("user-9").gender(DomainEnums.Gender.MALE).build();
        Preference preference = basePreference("profile-viewer9");
        preference.setMinHeightCm(160);
        preference.setMaxHeightCm(175);

        Profile withinRange = candidate("tall-ok", 28, null, null, null, null);
        withinRange.setHeightCm(168);
        Profile outsideRange = candidate("too-tall", 28, null, null, null, null);
        outsideRange.setHeightCm(200);

        when(profileService.findOwnProfileOrThrow("user-9")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer9")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer9")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(outsideRange, withinRange)));

        List<MatchResponse> matches = matchingService.getMatches("user-9");

        assertThat(matches.get(0).getProfileId()).isEqualTo("tall-ok");
        assertThat(matches.get(0).getScore()).isGreaterThan(matches.get(1).getScore());
    }

    @Test
    void candidateWithNoRecordedHeightScoresNeutrallyRatherThanZero() {
        Profile viewer = Profile.builder().id("profile-viewer10").userId("user-10").gender(DomainEnums.Gender.MALE).build();
        Preference preference = basePreference("profile-viewer10");
        preference.setMinHeightCm(160);
        preference.setMaxHeightCm(175);

        Profile noHeight = candidate("no-height", 28, null, null, null, null);

        when(profileService.findOwnProfileOrThrow("user-10")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer10")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer10")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(noHeight)));

        List<MatchResponse> matches = matchingService.getMatches("user-10");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getScore()).isGreaterThan(0.0).isLessThan(100.0);
    }

    @Test
    void maritalStatusMismatchScoresLowerThanMatch() {
        Profile viewer = Profile.builder().id("profile-viewer11").userId("user-11").gender(DomainEnums.Gender.MALE).build();
        Preference preference = basePreference("profile-viewer11");
        preference.setPreferredMaritalStatuses(List.of(DomainEnums.MaritalStatus.NEVER_MARRIED));

        Profile matching = candidate("never-married", 28, null, null, null, null);
        matching.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);
        Profile mismatched = candidate("divorced", 28, null, null, null, null);
        mismatched.setMaritalStatus(DomainEnums.MaritalStatus.DIVORCED);

        when(profileService.findOwnProfileOrThrow("user-11")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer11")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer11")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(mismatched, matching)));

        List<MatchResponse> matches = matchingService.getMatches("user-11");

        assertThat(matches.get(0).getProfileId()).isEqualTo("never-married");
        assertThat(matches.get(0).getScore()).isGreaterThan(matches.get(1).getScore());
    }

    @Test
    void candidateBelowMinimumIncomeScoresLowerThanCandidateAboveIt() {
        Profile viewer = Profile.builder().id("profile-viewer12").userId("user-12").gender(DomainEnums.Gender.MALE).build();
        Preference preference = basePreference("profile-viewer12");
        preference.setMinAnnualIncome(new BigDecimal("1000000"));

        Profile aboveMin = candidate("earns-enough", 28, null, null, null, null);
        aboveMin.setAnnualIncome(new BigDecimal("1500000"));
        Profile belowMin = candidate("earns-less", 28, null, null, null, null);
        belowMin.setAnnualIncome(new BigDecimal("500000"));

        when(profileService.findOwnProfileOrThrow("user-12")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer12")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer12")).thenReturn(Set.of());
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(belowMin, aboveMin)));

        List<MatchResponse> matches = matchingService.getMatches("user-12");

        assertThat(matches.get(0).getProfileId()).isEqualTo("earns-enough");
        assertThat(matches.get(0).getScore()).isGreaterThan(matches.get(1).getScore());
    }

    @Test
    void getMatchesExcludesProfilesInABlockRelationshipWithViewer() {
        Profile viewer = Profile.builder().id("profile-viewer7").userId("user-7").gender(DomainEnums.Gender.MALE).build();
        Preference preference = Preference.builder().profileId("profile-viewer7").minAge(20).maxAge(40)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of()).build();

        Profile blocked = candidate("blocked", 28, null, null, null, null);
        Profile visible = candidate("visible", 28, null, null, null, null);

        when(profileService.findOwnProfileOrThrow("user-7")).thenReturn(viewer);
        when(preferenceRepository.findByProfileId("profile-viewer7")).thenReturn(Optional.of(preference));
        when(profileVisibilityService.blockedRelatedProfileIds("profile-viewer7")).thenReturn(Set.of("blocked"));
        when(profileRepository.search(any(ProfileSearchCriteria.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(blocked, visible)));

        List<MatchResponse> matches = matchingService.getMatches("user-7");

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getProfileId()).isEqualTo("visible");
    }
}
