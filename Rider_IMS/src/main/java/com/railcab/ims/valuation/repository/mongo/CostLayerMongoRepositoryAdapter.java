package com.railcab.ims.valuation.repository.mongo;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.CostLayer;
import com.railcab.ims.valuation.CostLayerRepository;
import com.railcab.ims.valuation.persistence.mongo.CostLayerDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class CostLayerMongoRepositoryAdapter implements CostLayerRepository {

    private final CostLayerMongoSpringRepository springRepository;

    CostLayerMongoRepositoryAdapter(CostLayerMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CostLayer save(CostLayer layer) {
        return toDomain(springRepository.save(toDocument(layer)));
    }

    @Override
    public Optional<CostLayer> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<CostLayer> findByItemAndEntityWithRemainingOrderByReceivedAtAsc(String itemId, String legalEntityId) {
        return springRepository
                .findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(itemId, legalEntityId,
                        BigDecimal.ZERO)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<CostLayer> findByItemAndEntityWithRemainingOrderByReceivedAtDesc(String itemId, String legalEntityId) {
        return springRepository
                .findByItemIdAndLegalEntityIdAndRemainingQuantityGreaterThanOrderByReceivedAtDesc(itemId, legalEntityId,
                        BigDecimal.ZERO)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<CostLayer> findWeightedAverageLayer(String itemId, String legalEntityId, String siteId) {
        return springRepository.findById(weightedAverageLayerId(itemId, legalEntityId, siteId)).map(this::toDomain);
    }

    @Override
    public Optional<CostLayer> findBySerialNumber(String serialNumber) {
        return springRepository.findBySerialNumber(serialNumber).map(this::toDomain);
    }

    @Override
    public BigDecimal totalValue(String itemId, String legalEntityId) {
        return springRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId).stream()
                .map(doc -> doc.getRemainingQuantity().multiply(doc.getUnitCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String weightedAverageLayerId(String itemId, String legalEntityId, String siteId) {
        return "WAVG:" + itemId + ":" + legalEntityId + (siteId == null ? "" : ":" + siteId);
    }

    private CostLayer toDomain(CostLayerDocument doc) {
        return CostLayer.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .legalEntityId(doc.getLegalEntityId())
                .siteId(doc.getSiteId())
                .serialNumber(doc.getSerialNumber())
                .receivedAt(doc.getReceivedAt())
                .originalQuantity(doc.getOriginalQuantity())
                .remainingQuantity(doc.getRemainingQuantity())
                .unitCost(doc.getUnitCost())
                .currency(doc.getCurrency())
                .sourceMovementId(doc.getSourceMovementId())
                .version(doc.getVersion())
                .build();
    }

    private CostLayerDocument toDocument(CostLayer layer) {
        return CostLayerDocument.builder()
                .id(layer.getId())
                .itemId(layer.getItemId())
                .legalEntityId(layer.getLegalEntityId())
                .siteId(layer.getSiteId())
                .serialNumber(layer.getSerialNumber())
                .receivedAt(layer.getReceivedAt())
                .originalQuantity(layer.getOriginalQuantity())
                .remainingQuantity(layer.getRemainingQuantity())
                .unitCost(layer.getUnitCost())
                .currency(layer.getCurrency())
                .sourceMovementId(layer.getSourceMovementId())
                .version(layer.getVersion())
                .build();
    }
}
