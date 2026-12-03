package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Block;
import org.springframework.stereotype.Component;

@Component
class BlockEntityMapper {

    BlockEntity toEntity(Block block) {
        if (block == null) return null;
        return BlockEntity.builder()
                .id(block.getId())
                .blockerProfileId(block.getBlockerProfileId())
                .blockedProfileId(block.getBlockedProfileId())
                .createdAt(block.getCreatedAt())
                .build();
    }

    Block toDomain(BlockEntity entity) {
        if (entity == null) return null;
        return Block.builder()
                .id(entity.getId())
                .blockerProfileId(entity.getBlockerProfileId())
                .blockedProfileId(entity.getBlockedProfileId())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
