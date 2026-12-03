package com.matrimonial.api.service.ops;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.OpsBlockResponse;
import com.matrimonial.api.repository.BlockRepository;
import com.matrimonial.api.repository.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Read-only, cross-user visibility into Block records - blocks are already visible per-user via
 * BlockService.listBlocked, this just gives ops a platform-wide view for moderation context (e.g.
 * confirming a reported user is already blocked by others) without adding any new write path.
 */
@Service
@RequiredArgsConstructor
public class OpsBlockService {

    private final BlockRepository blockRepository;
    private final ProfileRepository profileRepository;
    private final com.matrimonial.api.service.identity.OrganizationVisibility organizationVisibility;

    public Page<OpsBlockResponse> list(Pageable pageable) {
        var recent = blockRepository.findRecent(pageable.getPageNumber(), pageable.getPageSize());
        // Only the blocks of the caller's own organization's members.
        List<OpsBlockResponse> content = recent.stream()
                .filter(block -> organizationVisibility.callerCanSeeProfileId(block.getBlockerProfileId()))
                .map(this::toResponse)
                .toList();
        long hidden = recent.size() - content.size();
        return new PageImpl<>(content, pageable, Math.max(0, blockRepository.count() - hidden));
    }

    private OpsBlockResponse toResponse(Block block) {
        String blockerFullName = profileRepository.findById(block.getBlockerProfileId())
                .map(Profile::getFullName)
                .orElse(null);
        String blockedFullName = profileRepository.findById(block.getBlockedProfileId())
                .map(Profile::getFullName)
                .orElse(null);

        return OpsBlockResponse.builder()
                .id(block.getId())
                .blockerProfileId(block.getBlockerProfileId())
                .blockerFullName(blockerFullName)
                .blockedProfileId(block.getBlockedProfileId())
                .blockedFullName(blockedFullName)
                .createdAt(block.getCreatedAt())
                .build();
    }
}
