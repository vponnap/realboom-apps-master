package com.matrimonial.api.service.referral;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.dto.ReferredUserResponse;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Referral tracking only - no reward/payment mechanism (out of MVP1 scope). A code is
 * generated once per Profile (see ProfileService), cited optionally at registration
 * (RegisterRequest.referralCode) before the referred user necessarily has a profile of
 * their own yet, so the Referral row keys on their userId rather than a profileId.
 */
@Service
@RequiredArgsConstructor
public class ReferralService {

    private final ReferralRepository referralRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;

    /**
     * An unknown/invalid code is silently ignored rather than rejecting the registration -
     * blocking signups over a typo'd referral code would work against the point of a
     * referral system.
     *
     * @return the user id of the referrer when the code was recognised and recorded (so the caller can tell the attribution owner)
     */
    public Optional<String> recordReferral(String referralCode, String referredUserId) {
        if (referralCode == null || referralCode.isBlank()) {
            return Optional.empty();
        }

        String normalizedCode = referralCode.trim().toUpperCase();

        return profileRepository.findByReferralCode(normalizedCode).map(referrer -> {
            referralRepository.save(Referral.builder()
                    .code(normalizedCode)
                    .referrerProfileId(referrer.getId())
                    .referredUserId(referredUserId)
                    .createdAt(Instant.now())
                    .build());
            return referrer.getUserId();
        });
    }

    public List<ReferredUserResponse> listMyReferrals(String userId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        return referralRepository.findByReferrerProfileId(viewer.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Same underlying fetch as listMyReferrals - bounded by a user's own referral activity. */
    public Page<ReferredUserResponse> listMyReferralsPage(String userId, Pageable pageable) {
        return InMemoryPaginator.paginate(listMyReferrals(userId), pageable,
                java.util.Comparator.comparing(ReferredUserResponse::getCreatedAt).reversed());
    }

    private ReferredUserResponse toResponse(Referral referral) {
        Profile referredProfile = profileRepository.findByUserId(referral.getReferredUserId()).orElse(null);
        return ReferredUserResponse.builder()
                .referredUserId(referral.getReferredUserId())
                .referredProfileId(referredProfile != null ? referredProfile.getId() : null)
                .referredProfileFullName(referredProfile != null ? referredProfile.getFullName() : null)
                .createdAt(referral.getCreatedAt())
                .rewardCredits(referral.getRewardCredits())
                .build();
    }
}
