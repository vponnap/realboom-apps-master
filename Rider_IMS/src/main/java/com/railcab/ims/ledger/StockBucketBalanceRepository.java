package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Store-agnostic port. Implemented by {@code StockBucketBalanceMongoRepositoryAdapter} or
 * {@code StockBucketBalanceJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface StockBucketBalanceRepository {

    Optional<StockBucketBalance> findByBucketKey(String bucketKey);

    /**
     * Atomically applies {@code delta} to the bucket's quantity, creating the row (starting from
     * zero) if it does not yet exist, and returns the resulting balance. Must be implemented as a
     * single atomic upsert at the store level (native {@code INSERT ... ON DUPLICATE KEY UPDATE}
     * for JPA/MySQL, {@code findOneAndUpdate({$inc}, upsert=true)} for Mongo) — never
     * read-then-write from application code, which would race under concurrent posting to the
     * same bucket.
     */
    StockBucketBalance applyDelta(MovementEndpoint endpoint, BigDecimal delta);

    Page<StockBucketBalance> search(String legalEntityId, String siteId, String locationId, String itemId,
            String lot, String serial, Pageable pageable);

    List<StockBucketBalance> findByLocationId(String locationId);

    boolean isOnHandZeroForItem(String itemId);
}
