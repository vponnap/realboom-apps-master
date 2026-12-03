package com.railcab.ims.security.rbac.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.security.rbac.persistence.jpa.RoleEntity;

interface RoleJpaSpringRepository extends JpaRepository<RoleEntity, String> {
    Optional<RoleEntity> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);
}
