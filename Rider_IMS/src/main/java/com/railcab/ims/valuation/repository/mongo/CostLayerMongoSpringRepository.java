package com.railcab.ims.valuation.repository.mongo;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.valuation.persistence.mongo.CostLayerDocument;

interface CostLayerMongoSpringRepository extends MongoRepository<CostLayerDocument, String> {

    List<CostLayerDocument> findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(
            String itemId, String legalEntityId, BigDecimal remainingQuantity);

    List<CostLayerDocument> findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtDesc(
            String itemId, String legalEntityId, BigDecimal remainingQuantity);

    Optional<CostLayerDocument> findBySerialNumber(String serialNumber);

    List<CostLayerDocument> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
