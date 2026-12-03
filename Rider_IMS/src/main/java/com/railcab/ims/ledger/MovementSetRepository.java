package com.railcab.ims.ledger;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code MovementSetMongoRepositoryAdapter} or
 * {@code MovementSetJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface MovementSetRepository {
    MovementSet save(MovementSet movementSet);

    Optional<MovementSet> findById(String id);

    Optional<MovementSet> findByIdempotencyKey(String idempotencyKey);

    Optional<MovementSet> findByReversalOfSetId(String reversalOfSetId);
}
