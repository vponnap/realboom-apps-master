package com.railcab.ims.traceability.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.traceability.persistence.jpa.SerialUnitEntity;

interface SerialUnitJpaSpringRepository extends JpaRepository<SerialUnitEntity, String> {
}
