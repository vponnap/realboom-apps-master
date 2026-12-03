package com.railcab.ims.valuation.repository.jpa;

import java.util.HashMap;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.CostMethodPolicy;
import com.railcab.ims.valuation.CostMethodPolicyRepository;
import com.railcab.ims.valuation.persistence.jpa.CostMethodPolicyEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class CostMethodPolicyJpaRepositoryAdapter implements CostMethodPolicyRepository {

    private final CostMethodPolicyJpaSpringRepository springRepository;

    CostMethodPolicyJpaRepositoryAdapter(CostMethodPolicyJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CostMethodPolicy save(CostMethodPolicy policy) {
        return toDomain(springRepository.save(toEntity(policy)));
    }

    @Override
    public Optional<CostMethodPolicy> findByLegalEntityId(String legalEntityId) {
        return springRepository.findById(legalEntityId).map(this::toDomain);
    }

    private CostMethodPolicy toDomain(CostMethodPolicyEntity entity) {
        return CostMethodPolicy.builder()
                .legalEntityId(entity.getLegalEntityId())
                .defaultMethod(entity.getDefaultMethod())
                .itemOverrides(entity.getItemOverrides() == null ? new HashMap<>() : new HashMap<>(entity.getItemOverrides()))
                .version(entity.getVersion())
                .build();
    }

    private CostMethodPolicyEntity toEntity(CostMethodPolicy policy) {
        return CostMethodPolicyEntity.builder()
                .legalEntityId(policy.getLegalEntityId())
                .defaultMethod(policy.getDefaultMethod())
                .itemOverrides(policy.getItemOverrides() == null ? new HashMap<>() : new HashMap<>(policy.getItemOverrides()))
                .version(policy.getVersion())
                .build();
    }
}
