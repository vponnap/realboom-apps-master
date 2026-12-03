package com.matrimonial.api.service.profile;




import com.matrimonial.api.util.Money;
import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.exception.InvalidProfileDataException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.PreferenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PreferenceServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private PreferenceRepository preferenceRepository;

    private PreferenceService preferenceService;

    @BeforeEach
    void setUp() {
        preferenceService = new PreferenceService(profileService, preferenceRepository);
    }

    @Test
    void getOwnPreferenceReturnsExistingPreference() {
        Profile profile = Profile.builder().id("profile-1").userId("user-1").build();
        Preference preference = Preference.builder()
                .id("pref-1").profileId("profile-1").minAge(25).maxAge(35)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of())
                .build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(preferenceRepository.findByProfileId("profile-1")).thenReturn(Optional.of(preference));

        PreferenceResponse response = preferenceService.getOwnPreference("user-1");

        assertThat(response.getMinAge()).isEqualTo(25);
        assertThat(response.getMaxAge()).isEqualTo(35);
    }

    @Test
    void getOwnPreferenceThrowsWhenNoProfile() {
        when(profileService.findOwnProfileOrThrow("user-2")).thenThrow(new ProfileNotFoundException());

        assertThatThrownBy(() -> preferenceService.getOwnPreference("user-2"))
                .isInstanceOf(ProfileNotFoundException.class);
    }

    @Test
    void updatePreferenceRejectsMinAgeGreaterThanMaxAge() {
        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(40);
        request.setMaxAge(30);

        assertThatThrownBy(() -> preferenceService.updatePreference("user-1", request))
                .isInstanceOf(InvalidProfileDataException.class);
    }

    @Test
    void updatePreferenceSucceedsForValidRange() {
        Profile profile = Profile.builder().id("profile-3").userId("user-3").build();
        Preference existing = Preference.builder()
                .id("pref-3").profileId("profile-3").minAge(18).maxAge(99)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of())
                .build();

        when(profileService.findOwnProfileOrThrow("user-3")).thenReturn(profile);
        when(preferenceRepository.findByProfileId("profile-3")).thenReturn(Optional.of(existing));
        when(preferenceRepository.save(any(Preference.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(28);
        request.setMaxAge(38);
        request.setPreferredCommunities(List.of("Community A"));
        request.setPreferredDiets(List.of(DomainEnums.Diet.VEGETARIAN));

        PreferenceResponse response = preferenceService.updatePreference("user-3", request);

        assertThat(response.getMinAge()).isEqualTo(28);
        assertThat(response.getMaxAge()).isEqualTo(38);
        assertThat(response.getPreferredCommunities()).containsExactly("Community A");
        assertThat(response.getPreferredDiets()).containsExactly(DomainEnums.Diet.VEGETARIAN);
    }

    @Test
    void updatePreferenceRejectsMinHeightGreaterThanMaxHeight() {
        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(18);
        request.setMaxAge(99);
        request.setMinHeightCm(180);
        request.setMaxHeightCm(160);

        assertThatThrownBy(() -> preferenceService.updatePreference("user-1", request))
                .isInstanceOf(InvalidProfileDataException.class);
    }

    @Test
    void updatePreferenceRejectsMinIncomeGreaterThanMaxIncome() {
        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(18);
        request.setMaxAge(99);
        request.setMinAnnualIncome(Money.of(new BigDecimal("2000000"), "INR"));
        request.setMaxAnnualIncome(Money.of(new BigDecimal("1000000"), "INR"));

        assertThatThrownBy(() -> preferenceService.updatePreference("user-1", request))
                .isInstanceOf(InvalidProfileDataException.class);
    }

    @Test
    void updatePreferenceWiresThroughHeightMaritalStatusAndIncome() {
        Profile profile = Profile.builder().id("profile-4").userId("user-4").build();
        Preference existing = Preference.builder()
                .id("pref-4").profileId("profile-4").minAge(18).maxAge(99)
                .preferredCommunities(List.of()).preferredLocations(List.of())
                .preferredEducation(List.of()).preferredProfessions(List.of())
                .preferredMaritalStatuses(List.of())
                .build();

        when(profileService.findOwnProfileOrThrow("user-4")).thenReturn(profile);
        when(preferenceRepository.findByProfileId("profile-4")).thenReturn(Optional.of(existing));
        when(preferenceRepository.save(any(Preference.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(25);
        request.setMaxAge(35);
        request.setMinHeightCm(160);
        request.setMaxHeightCm(180);
        request.setPreferredMaritalStatuses(List.of(DomainEnums.MaritalStatus.NEVER_MARRIED));
        request.setMinAnnualIncome(Money.of(new BigDecimal("500000"), "INR"));
        request.setMaxAnnualIncome(Money.of(new BigDecimal("2000000"), "INR"));

        PreferenceResponse response = preferenceService.updatePreference("user-4", request);

        assertThat(response.getMinHeightCm()).isEqualTo(160);
        assertThat(response.getMaxHeightCm()).isEqualTo(180);
        assertThat(response.getPreferredMaritalStatuses()).containsExactly(DomainEnums.MaritalStatus.NEVER_MARRIED);
        assertThat(response.getMinAnnualIncome().value()).isEqualByComparingTo("500000");
        assertThat(response.getMaxAnnualIncome().value()).isEqualByComparingTo("2000000");
        // the stored income range carries the deployment currency (matrimonial.currency, INR by default)
        assertThat(existing.getMinAnnualIncomeCurrency()).isEqualTo("INR");
        assertThat(existing.getMaxAnnualIncomeCurrency()).isEqualTo("INR");

        request.setMaxAnnualIncome(null);
        preferenceService.updatePreference("user-4", request);
        assertThat(existing.getMaxAnnualIncomeCurrency()).isNull();
    }
}
