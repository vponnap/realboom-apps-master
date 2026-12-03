package com.railcab.ims.valuation.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.valuation.persistence.mongo.PurchasePriceVarianceDocument;

interface PurchasePriceVarianceMongoSpringRepository extends MongoRepository<PurchasePriceVarianceDocument, String> {
    List<PurchasePriceVarianceDocument> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
