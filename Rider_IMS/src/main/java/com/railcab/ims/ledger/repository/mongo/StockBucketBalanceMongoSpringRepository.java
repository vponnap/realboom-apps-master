package com.railcab.ims.ledger.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.ledger.persistence.mongo.StockBucketBalanceDocument;

interface StockBucketBalanceMongoSpringRepository extends MongoRepository<StockBucketBalanceDocument, String> {
    List<StockBucketBalanceDocument> findByLocationId(String locationId);

    long countByItemIdAndQuantityNot(String itemId, java.math.BigDecimal quantity);
}
