package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataMutualMatchJpaRepository extends JpaRepository<MutualMatchEntity, String> {
    Optional<MutualMatchEntity> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<MutualMatchEntity> findByProfileAIdOrProfileBId(String profileAId, String profileBId);

    long countByStatus(DomainEnums.MutualMatchStatus status);

    List<MutualMatchEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
