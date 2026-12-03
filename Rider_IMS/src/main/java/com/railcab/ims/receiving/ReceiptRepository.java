package com.railcab.ims.receiving;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code ReceiptMongoRepositoryAdapter} or
 * {@code ReceiptJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface ReceiptRepository {
    ReceiptDocument save(ReceiptDocument receipt);

    Optional<ReceiptDocument> findById(String id);
}
