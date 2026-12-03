package com.railcab.ims.traceability;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code RecallMongoRepositoryAdapter} or
 * {@code RecallJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface RecallRepository {
    Recall save(Recall recall);

    Optional<Recall> findById(String id);
}
