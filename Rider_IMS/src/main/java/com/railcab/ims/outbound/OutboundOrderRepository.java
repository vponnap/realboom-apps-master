package com.railcab.ims.outbound;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code OutboundOrderMongoRepositoryAdapter} or
 * {@code OutboundOrderJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface OutboundOrderRepository {
    OutboundOrder save(OutboundOrder order);

    Optional<OutboundOrder> findById(String id);
}
