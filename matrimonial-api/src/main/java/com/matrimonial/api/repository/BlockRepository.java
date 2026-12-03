package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Block;

import java.util.List;

public interface BlockRepository {
    Block save(Block block);
    boolean existsByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);
    List<Block> findByBlockerProfileId(String blockerProfileId);
    List<Block> findByBlockerProfileIdOrBlockedProfileId(String profileId, String sameProfileId);
    void deleteByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);

    /** Most-recent-first, paginated - every block across all users, for ops visibility. */
    List<Block> findRecent(int page, int size);

    long count();
}
