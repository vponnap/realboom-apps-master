package com.railcab.ims.valuation.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.valuation.persistence.mongo.StandardCostDocument;

interface StandardCostMongoSpringRepository extends MongoRepository<StandardCostDocument, String> {
    Optional<StandardCostDocument> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
