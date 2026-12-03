package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface SpringDataBlockJpaRepository extends JpaRepository<BlockEntity, String> {
    boolean existsByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);
    List<BlockEntity> findByBlockerProfileId(String blockerProfileId);
    List<BlockEntity> findByBlockerProfileIdOrBlockedProfileId(String profileId, String sameProfileId);
    void deleteByBlockerProfileIdAndBlockedProfileId(String blockerProfileId, String blockedProfileId);
}
