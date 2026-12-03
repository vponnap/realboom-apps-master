package com.railcab.ims.valuation.repository.jpa;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.PurchasePriceVariance;
import com.railcab.ims.valuation.PurchasePriceVarianceRepository;
import com.railcab.ims.valuation.persistence.jpa.PurchasePriceVarianceEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class PurchasePriceVarianceJpaRepositoryAdapter implements PurchasePriceVarianceRepository {

    private final PurchasePriceVarianceJpaSpringRepository springRepository;

    PurchasePriceVarianceJpaRepositoryAdapter(PurchasePriceVarianceJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public PurchasePriceVariance save(PurchasePriceVariance ppv) {
        return toDomain(springRepository.save(toEntity(ppv)));
    }

    @Override
    public List<PurchasePriceVariance> findByItemIdAndLegalEntityId(String itemId, String legalEntityId) {
        return springRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId).stream().map(this::toDomain).toList();
    }

    private PurchasePriceVariance toDomain(PurchasePriceVarianceEntity entity) {
        return PurchasePriceVariance.builder()
                .id(entity.getId())
                .itemId(entity.getItemId())
                .legalEntityId(entity.getLegalEntityId())
                .quantity(entity.getQuantity())
                .standardCost(entity.getStandardCost())
                .actualCost(entity.getActualCost())
                .variance(entity.getVariance())
                .sourceMovementId(entity.getSourceMovementId())
                .occurredAt(entity.getOccurredAt())
                .build();
    }

    private PurchasePriceVarianceEntity toEntity(PurchasePriceVariance ppv) {
        return PurchasePriceVarianceEntity.builder()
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
