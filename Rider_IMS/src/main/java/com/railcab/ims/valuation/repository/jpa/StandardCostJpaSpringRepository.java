package com.railcab.ims.valuation.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.valuation.persistence.jpa.StandardCostEntity;

interface StandardCostJpaSpringRepository extends JpaRepository<StandardCostEntity, String> {
    Optional<StandardCostEntity> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
