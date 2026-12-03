package com.railcab.ims.security.rbac.repository.jpa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.security.rbac.persistence.jpa.RoleAssignmentEntity;

interface RoleAssignmentJpaSpringRepository extends JpaRepository<RoleAssignmentEntity, String> {
    List<RoleAssignmentEntity> findByUserId(String userId);
}
