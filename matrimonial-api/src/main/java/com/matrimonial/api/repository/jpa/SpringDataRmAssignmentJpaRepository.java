package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataRmAssignmentJpaRepository extends JpaRepository<RmAssignmentEntity, String> {
    Optional<RmAssignmentEntity> findByProfileId(String profileId);

    List<RmAssignmentEntity> findByOpsUserId(String opsUserId);
}
