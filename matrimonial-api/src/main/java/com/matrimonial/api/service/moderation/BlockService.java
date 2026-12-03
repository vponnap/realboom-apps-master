package com.matrimonial.api.service.moderation;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.BlockedProfileResponse;
import com.matrimonial.api.exception.InvalidBlockException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BlockService {

    private final BlockRepository blockRepository;
    private final ProfileRepository profileRepository;
    private final ProfileService profileService;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public void blockProfile(String userId, String targetProfileId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        if (viewer.getId().equals(targetProfileId)) {
            throw new InvalidBlockException("You cannot block yourself");
        }
        Profile target = profileRepository.findById(targetProfileId).orElseThrow(ProfileNotFoundException::new);
        if (!organizationVisibility.canSee(userId, target)) {
            throw new ProfileNotFoundException();
        }

        if (blockRepository.existsByBlockerProfileIdAndBlockedProfileId(viewer.getId(), targetProfileId)) {
            return;
        }

        blockRepository.save(Block.builder()
                .blockerProfileId(viewer.getId())
                .blockedProfileId(targetProfileId)
                .createdAt(Instant.now())
                .build());
    }

    public void unblockProfile(String userId, String targetProfileId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        blockRepository.deleteByBlockerProfileIdAndBlockedProfileId(viewer.getId(), targetProfileId);
    }

    public List<BlockedProfileResponse> listBlocked(String userId) {
        Profile viewer = profileService.findOwnProfileOrThrow(userId);
        return blockRepository.findByBlockerProfileId(viewer.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Same underlying fetch as listBlocked - a user's own block list is small by nature. */
    public Page<BlockedProfileResponse> listBlockedPage(String userId, Pageable pageable) {
        return InMemoryPaginator.paginate(listBlocked(userId), pageable,
                java.util.Comparator.comparing(BlockedProfileResponse::getBlockedAt).reversed());
    }

    private BlockedProfileResponse toResponse(Block block) {
        Profile blocked = profileRepository.findById(block.getBlockedProfileId()).orElse(null);
        return BlockedProfileResponse.builder()
                .profileId(block.getBlockedProfileId())
                .fullName(blocked != null ? blocked.getFullName() : null)
                .blockedAt(block.getCreatedAt())
                .build();
    }
}
