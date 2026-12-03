package com.railcab.ims.counting;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code CountMongoRepositoryAdapter} or
 * {@code CountJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface CountRepository {
    CountDocument save(CountDocument count);

    Optional<CountDocument> findById(String id);
}
