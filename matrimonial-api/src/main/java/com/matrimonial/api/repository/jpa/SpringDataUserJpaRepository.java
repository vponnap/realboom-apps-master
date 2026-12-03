package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataUserJpaRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByEmail(String email);

    List<UserEntity> findByPhoneNumber(String phoneNumber);

    Optional<UserEntity> findByGoogleId(String googleId);

    boolean existsByEmail(String email);

    boolean existsByRolesContaining(DomainEnums.Role role);

    List<UserEntity> findByRolesContaining(DomainEnums.Role role);

    List<UserEntity> findByTenantIdIsNull(org.springframework.data.domain.Pageable pageable);

    long countByAccountStatus(DomainEnums.AccountStatus accountStatus);

    List<UserEntity> findByAccountStatus(DomainEnums.AccountStatus accountStatus);

    List<UserEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
