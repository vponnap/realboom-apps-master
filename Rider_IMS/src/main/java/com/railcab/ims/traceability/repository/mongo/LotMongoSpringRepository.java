package com.railcab.ims.traceability.repository.mongo;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import com.railcab.ims.traceability.persistence.mongo.LotDocument;

interface LotMongoSpringRepository extends MongoRepository<LotDocument, String> {

    List<LotDocument> findByItemId(String itemId);

    /** FR-TRC-007 FEFO: earliest-expiring allocatable lots for an item, soonest first. */
    @Query("{ 'itemId': ?0, 'qualityStatus': { $nin: ['HOLD', 'REJECTED', 'QUARANTINE'] }, "
            + "'recallId': null, $or: [ { 'expiryDate': null }, { 'expiryDate': { $gt: ?1 } } ] }")
    List<LotDocument> findAllocatableByItemOrderByExpiryAsc(String itemId, LocalDate asOf, Sort sort);

    /** FR-TRC-005: mass hold by lot range/supplier lot — matches on a lot-number prefix. */
    List<LotDocument> findByItemIdAndLotNumberStartingWith(String itemId, String prefix);

    List<LotDocument> findByRecallId(String recallId);
}
