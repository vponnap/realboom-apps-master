package com.railcab.ims.traceability;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code LotMongoRepositoryAdapter} or
 * {@code LotJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface LotRepository {
    Lot save(Lot lot);

    Optional<Lot> findById(String id);

    List<Lot> findByItemId(String itemId);

    /** FR-TRC-007 FEFO: earliest-expiring allocatable lots for an item, soonest first. */
    List<Lot> findAllocatableByItemOrderByExpiryAsc(String itemId, LocalDate asOf);

    /** FR-TRC-005: mass hold by lot range/supplier lot — matches on a lot-number prefix. */
    List<Lot> findByItemIdAndLotNumberStartingWith(String itemId, String prefix);

    List<Lot> findByRecallId(String recallId);
}
