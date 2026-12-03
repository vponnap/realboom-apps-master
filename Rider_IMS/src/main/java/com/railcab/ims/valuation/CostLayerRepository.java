package com.railcab.ims.valuation;

import java.util.List;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code CostLayerMongoRepositoryAdapter} or
 * {@code CostLayerJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface CostLayerRepository {
    CostLayer save(CostLayer layer);

    Optional<CostLayer> findById(String id);

    /** FIFO order: oldest received first. */
    List<CostLayer> findByItemAndEntityWithRemainingOrderByReceivedAtAsc(String itemId, String legalEntityId);

    /** LIFO order: newest received first. */
    List<CostLayer> findByItemAndEntityWithRemainingOrderByReceivedAtDesc(String itemId, String legalEntityId);

    /** The single continually-reblended layer used to represent WEIGHTED_AVERAGE (see CostLayer's class comment). */
    Optional<CostLayer> findWeightedAverageLayer(String itemId, String legalEntityId, String siteId);

    Optional<CostLayer> findBySerialNumber(String serialNumber);

    /** Current valuation: sum(remainingQuantity * unitCost) for an item/entity. */
    java.math.BigDecimal totalValue(String itemId, String legalEntityId);
}
