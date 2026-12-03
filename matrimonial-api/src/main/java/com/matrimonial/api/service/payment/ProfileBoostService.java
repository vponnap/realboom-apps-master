package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileBoost;
import com.matrimonial.api.dto.ProfileBoostResponse;
import com.matrimonial.api.repository.ProfileBoostRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletCreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Spends the configured profile-boost price from the caller's RealBoom wallet to extend their own profile boost - see
 * OperationalSettingsService.boostDurationHours() for the ops-tunable duration.
 * Activating again while already boosted extends from now, not from the existing
 * expiry ("spend now, no stacking logic"). The idempotency key includes the current boost's last update, so a
 * retry of the same activation never charges twice while the next activation is a new charge.
 */
@Service
@RequiredArgsConstructor
public class ProfileBoostService {

    private final ProfileService profileService;
    private final ProfileBoostRepository profileBoostRepository;
    private final WalletCreditService walletCreditService;
    private final OperationalSettingsService operationalSettingsService;

    public ProfileBoostResponse activate(String userId) {
        Profile profile = profileService.findOwnProfileOrThrow(userId);
        java.util.Optional<ProfileBoost> existing = profileBoostRepository.findByProfileId(profile.getId());
        String discriminator = existing.map(ProfileBoost::getUpdatedAt).map(at -> String.valueOf(at.toEpochMilli()))
                .orElse("0");

        ProfileBoost saved = walletCreditService.spend(userId, CreditAction.PROFILE_BOOST, profile.getId(),
                discriminator, () -> {
                    Instant now = Instant.now();
                    ProfileBoost boost = existing.orElseGet(() -> ProfileBoost.builder().profileId(profile.getId()).build());
                    boost.setBoostedUntil(now.plus(operationalSettingsService.boostDurationHours(), ChronoUnit.HOURS));
                    boost.setUpdatedAt(now);
                    return profileBoostRepository.save(boost);
                });

        return ProfileBoostResponse.builder().boostedUntil(saved.getBoostedUntil()).build();
    }

    /** Used by SearchService to rank currently-boosted profiles first within a results page. */
    public Set<String> currentlyBoostedProfileIds(Collection<String> profileIds) {
        Instant now = Instant.now();
        return profileBoostRepository.findByProfileIdIn(profileIds).stream()
                .filter(boost -> boost.getBoostedUntil().isAfter(now))
                .map(ProfileBoost::getProfileId)
                .collect(Collectors.toSet());
    }
}
