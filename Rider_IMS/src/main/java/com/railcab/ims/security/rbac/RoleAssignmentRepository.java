package com.railcab.ims.security.rbac;

import java.util.List;
import java.util.Optional;

public interface RoleAssignmentRepository {
    RoleAssignment save(RoleAssignment assignment);

    Optional<RoleAssignment> findById(String id);

    List<RoleAssignment> findByUserId(String userId);
}
