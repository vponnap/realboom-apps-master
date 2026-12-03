package com.railcab.ims.ledger.repository.jpa;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.ledger.persistence.jpa.MovementSetEntity;

interface MovementSetJpaSpringRepository extends JpaRepository<MovementSetEntity, String> {
    Optional<MovementSetEntity> findByIdempotencyKey(String idempotencyKey);

    Optional<MovementSetEntity> findByReversalOfSetId(String reversalOfSetId);
}
