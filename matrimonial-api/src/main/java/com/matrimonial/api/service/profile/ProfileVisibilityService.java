package com.matrimonial.api.service.profile;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.PrivacySettingRepository;
import com.matrimonial.api.service.interest.MutualMatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Central place for privacy-gating decisions, per CLAUDE.md's "every endpoint that
 * returns profile data must respect PrivacySetting" rule. Also the home for the
 * (separate, dynamic) block-relationship gate: unlike PrivacySetting, a block can start
 * or end at any time, including after a match/conversation already exists.
 *
 * MATCHES_ONLY is satisfied while an active MutualMatch exists between the two profiles -
 * see MutualMatchService, which is the authoritative source (not Interest.ACCEPTED
 * directly, since unmatching must be able to revoke this without touching Interest history).
 */
@Service
@RequiredArgsConstructor
public class ProfileVisibilityService {

    private final PrivacySettingRepository privacySettingRepository;
    private final BlockRepository blockRepository;
    private final MutualMatchService mutualMatchService;

    public boolean isFullProfileVisible(String targetProfileId, String viewerProfileId) {
        if (targetProfileId.equals(viewerProfileId)) {
            return true;
        }

        DomainEnums.VisibilityLevel visibility = privacySettingRepository.findByProfileId(targetProfileId)
                .map(setting -> setting.getFullProfileVisibility())
                .orElse(DomainEnums.VisibilityLevel.NONE);

        return switch (visibility) {
            case ALL -> true;
            case NONE -> false;
            case MATCHES_ONLY -> isMutualMatch(targetProfileId, viewerProfileId);
        };
    }

    /**
     * Privacy-only - whether the profile owner's own contactInfoVisibility choice allows a
     * viewer to see phone/email at all. A separate payment gate (ContactRevealService) is
     * applied on top of this by the caller - this method knows nothing about subscriptions
     * or credits, same separation as isFullProfileVisible.
     */
    public boolean isContactInfoVisible(String targetProfileId, String viewerProfileId) {
        if (targetProfileId.equals(viewerProfileId)) {
            return true;
        }

        DomainEnums.VisibilityLevel visibility = privacySettingRepository.findByProfileId(targetProfileId)
                .map(setting -> setting.getContactInfoVisibility())
                .orElse(DomainEnums.VisibilityLevel.NONE);

        return switch (visibility) {
            case ALL -> true;
            case NONE -> false;
            case MATCHES_ONLY -> isMutualMatch(targetProfileId, viewerProfileId);
        };
    }

    public boolean isBlocked(String profileIdA, String profileIdB) {
        return blockRepository.existsByBlockerProfileIdAndBlockedProfileId(profileIdA, profileIdB)
                || blockRepository.existsByBlockerProfileIdAndBlockedProfileId(profileIdB, profileIdA);
    }

    public Set<String> blockedRelatedProfileIds(String profileId) {
        return blockRepository.findByBlockerProfileIdOrBlockedProfileId(profileId, profileId).stream()
                .map(block -> otherProfileId(block, profileId))
                .collect(Collectors.toSet());
    }

    private String otherProfileId(Block block, String profileId) {
        return block.getBlockerProfileId().equals(profileId) ? block.getBlockedProfileId() : block.getBlockerProfileId();
    }

    /**
     * Whether an active MutualMatch exists between the two profiles. Public because photo
     * blurring (ProfilePhotoService) gates on this directly, independent of the profile
     * owner's PrivacySetting choice - not just used internally by isFullProfileVisible.
     */
    public boolean isMutualMatch(String targetProfileId, String viewerProfileId) {
        return mutualMatchService.isActiveMatch(targetProfileId, viewerProfileId);
    }
}
