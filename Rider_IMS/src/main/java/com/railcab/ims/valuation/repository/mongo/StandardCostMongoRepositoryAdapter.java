package com.railcab.ims.valuation.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.StandardCost;
import com.railcab.ims.valuation.StandardCostRepository;
import com.railcab.ims.valuation.persistence.mongo.StandardCostDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class StandardCostMongoRepositoryAdapter implements StandardCostRepository {

    private final StandardCostMongoSpringRepository springRepository;

    StandardCostMongoRepositoryAdapter(StandardCostMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public StandardCost save(StandardCost standardCost) {
        return toDomain(springRepository.save(toDocument(standardCost)));
    }

    @Override
    public Optional<StandardCost> findByItemIdAndLegalEntityId(String itemId, String legalEntityId) {
        return springRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId).map(this::toDomain);
    }

    private StandardCost toDomain(StandardCostDocument doc) {
        return StandardCost.builder()
                .id(doc.getId())
                .itemId(doc.getItemId())
                .legalEntityId(doc.getLegalEntityId())
                .cost(doc.getCost())
                .currency(doc.getCurrency())
                .effectiveFrom(doc.getEffectiveFrom())
                .version(doc.getVersion())
                .build();
    }

    private StandardCostDocument toDocument(StandardCost standardCost) {
        return StandardCostDocument.builder()
                .id(standardCost.getId())
                .itemId(standardCost.getItemId())
                .legalEntityId(standardCost.getLegalEntityId())
                .cost(standardCost.getCost())
                .currency(standardCost.getCurrency())
                .effectiveFrom(standardCost.getEffectiveFrom())
                .version(standardCost.getVersion())
                .build();
    }
}
