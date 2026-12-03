package com.railcab.ims.transfer;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code TransferOrderMongoRepositoryAdapter} or
 * {@code TransferOrderJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface TransferOrderRepository {
    TransferOrder save(TransferOrder transferOrder);

    Optional<TransferOrder> findById(String id);
}
