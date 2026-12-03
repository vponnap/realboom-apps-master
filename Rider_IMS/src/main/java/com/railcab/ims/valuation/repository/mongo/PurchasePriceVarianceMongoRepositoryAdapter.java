package com.railcab.ims.valuation.repository.mongo;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.PurchasePriceVariance;
import com.railcab.ims.valuation.PurchasePriceVarianceRepository;
import com.railcab.ims.valuation.persistence.mongo.PurchasePriceVarianceDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class PurchasePriceVarianceMongoRepositoryAdapter implements PurchasePriceVarianceRepository {

    private final PurchasePriceVarianceMongoSpringRepository springRepository;

    PurchasePriceVarianceMongoRepositoryAdapter(PurchasePriceVarianceMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public PurchasePriceVariance save(PurchasePriceVariance ppv) {
        return toDomain(springRepository.save(toDocument(ppv)));
    }

    @Override
    public List<PurchasePriceVariance> findByItemIdAndLegalEntityId(String itemId, String legalEntityId) {
        return springRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId).stream().map(this::toDomain).toList();
    }

    private PurchasePriceVariance toDomain(PurchasePriceVarianceDocument doc) {
        return PurchasePriceVariance.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .legalEntityId(doc.getLegalEntityId())
                .quantity(doc.getQuantity())
                .standardCost(doc.getStandardCost())
                .actualCost(doc.getActualCost())
                .variance(doc.getVariance())
                .sourceMovementId(doc.getSourceMovementId())
                .occurredAt(doc.getOccurredAt())
                .build();
    }

    private PurchasePriceVarianceDocument toDocument(PurchasePriceVariance ppv) {
        return PurchasePriceVarianceDocument.builder()
                .id(ppv.getId())
                .itemId(ppv.getItemId())
                .legalEntityId(ppv.getLegalEntityId())
                .quantity(ppv.getQuantity())
                .standardCost(ppv.getStandardCost())
                .actualCost(ppv.getActualCost())
                .variance(ppv.getVariance())
                .sourceMovementId(ppv.getSourceMovementId())
                .occurredAt(ppv.getOccurredAt())
                .build();
    }
}
