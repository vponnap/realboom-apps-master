package com.railcab.ims.ledger;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Store-agnostic, append-only port (BR-001) — deliberately has no update/delete method. Implemented
 * by {@code MovementMongoRepositoryAdapter} or {@code MovementJpaRepositoryAdapter} depending on
 * {@code railcab.ims.persistence.type}.
 */
public interface MovementRepository {
    Movement append(Movement movement);

    List<Movement> findByMovementSetId(String movementSetId);

    Page<Movement> findByBucketKey(String bucketKey, Pageable pageable);

    /** FR-ITM-005: has this item ever moved, on either side of a posting — regardless of current balance. */
    boolean existsByItemId(String itemId);

    /** FR-TRC-003/004: every movement (either side) referencing this item+lot, oldest first, for tracing. */
    List<Movement> findByItemIdAndLotOrderByPostedAtAsc(String itemId, String lot);
}
