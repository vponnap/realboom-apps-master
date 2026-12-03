package com.matrimonial.api.service.referral;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.dto.ReferredUserResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.service.profile.ProfileService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReferralServiceTest {

    @Mock
    private ReferralRepository referralRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ProfileService profileService;


    private ReferralService referralService;

    @BeforeEach
    void setUp() {
        referralService = new ReferralService(referralRepository, profileRepository, profileService);
    }

    @Test
    void recordReferralSavesReferralWhenCodeResolves() {
        Profile referrer = Profile.builder().id("profile-1").userId("referrer-user").build();
        when(profileRepository.findByReferralCode("ABC12345")).thenReturn(Optional.of(referrer));

        assertThat(referralService.recordReferral("abc12345", "user-2")).contains("referrer-user");

        ArgumentCaptor<Referral> captor = ArgumentCaptor.forClass(Referral.class);
        verify(referralRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("ABC12345");
        assertThat(captor.getValue().getReferrerProfileId()).isEqualTo("profile-1");
        assertThat(captor.getValue().getReferredUserId()).isEqualTo("user-2");
    }

    @Test
    void recordReferralSilentlyIgnoresUnknownCode() {
        when(profileRepository.findByReferralCode("UNKNOWN1")).thenReturn(Optional.empty());

        assertThat(referralService.recordReferral("UNKNOWN1", "user-2")).isEmpty();

        verify(referralRepository, never()).save(any());
    }

    @Test
    void recordReferralDoesNothingWhenCodeBlank() {
        referralService.recordReferral("", "user-2");
        referralService.recordReferral(null, "user-2");

        verify(profileRepository, never()).findByReferralCode(any());
        verify(referralRepository, never()).save(any());
    }

    @Test
    void listMyReferralsIncludesReferredProfileWhenItExists() {
        Profile viewer = Profile.builder().id("profile-1").build();
        Referral referral = Referral.builder().id("ref-1").code("ABC12345")
                .referrerProfileId("profile-1").referredUserId("user-2").createdAt(Instant.now()).build();
        Profile referredProfile = Profile.builder().id("profile-2").fullName("Bob").build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(referralRepository.findByReferrerProfileId("profile-1")).thenReturn(List.of(referral));
        when(profileRepository.findByUserId("user-2")).thenReturn(Optional.of(referredProfile));

        List<ReferredUserResponse> result = referralService.listMyReferrals("user-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getReferredUserId()).isEqualTo("user-2");
        assertThat(result.get(0).getReferredProfileId()).isEqualTo("profile-2");
        assertThat(result.get(0).getReferredProfileFullName()).isEqualTo("Bob");
    }

    @Test
    void listMyReferralsReturnsNullProfileFieldsWhenReferredUserHasNoProfileYet() {
        Profile viewer = Profile.builder().id("profile-1").build();
        Referral referral = Referral.builder().id("ref-1").code("ABC12345")
                .referrerProfileId("profile-1").referredUserId("user-2").createdAt(Instant.now()).build();

        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(viewer);
        when(referralRepository.findByReferrerProfileId("profile-1")).thenReturn(List.of(referral));
        when(profileRepository.findByUserId("user-2")).thenReturn(Optional.empty());

        List<ReferredUserResponse> result = referralService.listMyReferrals("user-1");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getReferredUserId()).isEqualTo("user-2");
        assertThat(result.get(0).getReferredProfileId()).isNull();
        assertThat(result.get(0).getReferredProfileFullName()).isNull();
    }
}
