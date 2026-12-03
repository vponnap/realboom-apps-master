package com.railcab.ims.ledger.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.ledger.persistence.jpa.ReasonCodeEntity;

interface ReasonCodeJpaSpringRepository extends JpaRepository<ReasonCodeEntity, String> {
}
