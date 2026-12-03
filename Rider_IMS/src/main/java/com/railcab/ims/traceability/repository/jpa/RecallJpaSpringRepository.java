package com.railcab.ims.traceability.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.traceability.persistence.jpa.RecallEntity;

interface RecallJpaSpringRepository extends JpaRepository<RecallEntity, String> {
}
