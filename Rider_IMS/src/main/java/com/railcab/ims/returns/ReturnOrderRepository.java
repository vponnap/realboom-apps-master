package com.railcab.ims.returns;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code ReturnOrderMongoRepositoryAdapter} or
 * {@code ReturnOrderJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface ReturnOrderRepository {
    ReturnOrder save(ReturnOrder returnOrder);

    Optional<ReturnOrder> findById(String id);
}
