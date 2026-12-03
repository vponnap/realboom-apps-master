package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Block;
import com.matrimonial.api.repository.document.BlockDocument;
import org.springframework.stereotype.Component;

@Component
public class BlockMapper {

    public BlockDocument toDocument(Block block) {
        if (block == null) return null;
        return BlockDocument.builder()
                .id(block.getId())
                .blockerProfileId(block.getBlockerProfileId())
                .blockedProfileId(block.getBlockedProfileId())
                .createdAt(block.getCreatedAt())
                .build();
    }

    public Block toDomain(BlockDocument document) {
        if (document == null) return null;
        return Block.builder()
                .id(document.getId())
                .blockerProfileId(document.getBlockerProfileId())
                .blockedProfileId(document.getBlockedProfileId())
                .createdAt(document.getCreatedAt())
                .build();
    }
}
