package com.matrimonial.api.service.payment;

import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileBoost;
import com.matrimonial.api.dto.ProfileBoostResponse;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.repository.ProfileBoostRepository;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletCreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileBoostServiceTest {

    @Mock
    private ProfileService profileService;

    @Mock
    private ProfileBoostRepository profileBoostRepository;

    @Mock
    private WalletCreditService walletCreditService;

    @Mock
    private OperationalSettingsService operationalSettingsService;

    private ProfileBoostService profileBoostService;

    @BeforeEach
    void setUp() {
        profileBoostService = new ProfileBoostService(profileService, profileBoostRepository, walletCreditService, operationalSettingsService);
    }

    @SuppressWarnings("unchecked")
    private void walletRunsTheBenefit(String discriminator) {
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.PROFILE_BOOST), eq("profile-1"), eq(discriminator),
                any())).thenAnswer(inv -> ((Supplier<Object>) inv.getArgument(4)).get());
    }

    @Test
    void activateChargesTheWalletAndSetsBoostedUntilDurationHoursOut() {
        Profile profile = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(operationalSettingsService.boostDurationHours()).thenReturn(24);
        when(profileBoostRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());
        when(profileBoostRepository.save(any(ProfileBoost.class))).thenAnswer(inv -> inv.getArgument(0));
        walletRunsTheBenefit("0");

        Instant before = Instant.now();
        ProfileBoostResponse response = profileBoostService.activate("user-1");
        Instant after = Instant.now();

        verify(walletCreditService).spend(eq("user-1"), eq(CreditAction.PROFILE_BOOST), eq("profile-1"), eq("0"), any());
        assertThat(response.getBoostedUntil()).isAfter(before.plusSeconds(23 * 3600));
        assertThat(response.getBoostedUntil()).isBefore(after.plusSeconds(24 * 3600 + 5));
    }

    @Test
    void activateExtendsExistingBoostRowRatherThanCreatingASecondOne() {
        Profile profile = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(operationalSettingsService.boostDurationHours()).thenReturn(24);
        Instant lastUpdate = Instant.now().minusSeconds(3600);
        ProfileBoost existing = ProfileBoost.builder().id("boost-1").profileId("profile-1")
                .boostedUntil(lastUpdate).updatedAt(lastUpdate).build();
        when(profileBoostRepository.findByProfileId("profile-1")).thenReturn(Optional.of(existing));
        when(profileBoostRepository.save(any(ProfileBoost.class))).thenAnswer(inv -> inv.getArgument(0));
        // the idempotency discriminator is the current boost's last update: a retry of this activation is free,
        // the next activation (after the row changed) is a new charge
        walletRunsTheBenefit(String.valueOf(lastUpdate.toEpochMilli()));

        profileBoostService.activate("user-1");

        ArgumentCaptor<ProfileBoost> captor = ArgumentCaptor.forClass(ProfileBoost.class);
        verify(profileBoostRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo("boost-1");
    }

    @Test
    void activateThrowsAndDoesNotSaveWhenNoCreditsAvailable() {
        Profile profile = Profile.builder().id("profile-1").build();
        when(profileService.findOwnProfileOrThrow("user-1")).thenReturn(profile);
        when(profileBoostRepository.findByProfileId("profile-1")).thenReturn(Optional.empty());
        when(walletCreditService.spend(eq("user-1"), eq(CreditAction.PROFILE_BOOST), eq("profile-1"), eq("0"), any()))
                .thenThrow(new InsufficientCreditsException());

        assertThatThrownBy(() -> profileBoostService.activate("user-1"))
                .isInstanceOf(InsufficientCreditsException.class);

        verify(profileBoostRepository, never()).save(any());
    }

    @Test
    void currentlyBoostedProfileIdsExcludesExpiredBoosts() {
        ProfileBoost active = ProfileBoost.builder().profileId("profile-active")
                .boostedUntil(Instant.now().plusSeconds(3600)).build();
        ProfileBoost expired = ProfileBoost.builder().profileId("profile-expired")
                .boostedUntil(Instant.now().minusSeconds(3600)).build();
        when(profileBoostRepository.findByProfileIdIn(any())).thenReturn(List.of(active, expired));

        Set<String> result = profileBoostService.currentlyBoostedProfileIds(List.of("profile-active", "profile-expired"));

        assertThat(result).containsExactly("profile-active");
    }
}
