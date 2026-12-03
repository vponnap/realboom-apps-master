package com.railcab.ims.ledger.repository.mongo;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import com.railcab.ims.ledger.persistence.mongo.MovementDocument;

interface MovementMongoSpringRepository extends MongoRepository<MovementDocument, String> {

    List<MovementDocument> findByMovementSetId(String movementSetId);

    Page<MovementDocument> findBySource_BucketKeyOrDest_BucketKey(String sourceKey, String destKey, Pageable pageable);

    boolean existsBySource_ItemIdOrDest_ItemId(String sourceItemId, String destItemId);

    @Query("{ $or: [ { 'source.itemId': ?0, 'source.lot': ?1 }, { 'dest.itemId': ?0, 'dest.lot': ?1 } ] }")
    List<MovementDocument> findByItemAndLot(String itemId, String lot, Sort sort);
}
