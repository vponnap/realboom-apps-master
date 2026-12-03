package com.railcab.ims.legalentity.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.legalentity.persistence.jpa.LegalEntityEntity;

interface LegalEntityJpaSpringRepository extends JpaRepository<LegalEntityEntity, String> {
    Optional<LegalEntityEntity> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);
}
