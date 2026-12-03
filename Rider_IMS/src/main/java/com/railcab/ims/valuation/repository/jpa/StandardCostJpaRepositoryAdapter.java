package com.railcab.ims.valuation.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.StandardCost;
import com.railcab.ims.valuation.StandardCostRepository;
import com.railcab.ims.valuation.persistence.jpa.StandardCostEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class StandardCostJpaRepositoryAdapter implements StandardCostRepository {

    private final StandardCostJpaSpringRepository springRepository;

    StandardCostJpaRepositoryAdapter(StandardCostJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public StandardCost save(StandardCost standardCost) {
        return toDomain(springRepository.save(toEntity(standardCost)));
    }

    @Override
    public Optional<StandardCost> findByItemIdAndLegalEntityId(String itemId, String legalEntityId) {
        return springRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId).map(this::toDomain);
    }

    private StandardCost toDomain(StandardCostEntity entity) {
        return StandardCost.builder()
                .id(entity.getId())
                .itemId(entity.getItemId())
                .legalEntityId(entity.getLegalEntityId())
                .cost(entity.getCost())
                .currency(entity.getCurrency())
                .effectiveFrom(entity.getEffectiveFrom())
                .version(entity.getVersion())
                .build();
    }

    private StandardCostEntity toEntity(StandardCost standardCost) {
        return StandardCostEntity.builder()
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
