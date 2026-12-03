package com.matrimonial.api.repository;

import com.matrimonial.api.domain.RmAssignment;

import java.util.List;
import java.util.Optional;

public interface RmAssignmentRepository {
    RmAssignment save(RmAssignment rmAssignment);

    Optional<RmAssignment> findByProfileId(String profileId);

    List<RmAssignment> findByOpsUserId(String opsUserId);
}
