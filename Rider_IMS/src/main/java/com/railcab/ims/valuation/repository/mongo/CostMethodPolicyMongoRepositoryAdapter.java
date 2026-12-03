package com.railcab.ims.valuation.repository.mongo;

import java.util.HashMap;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.valuation.CostMethodPolicy;
import com.railcab.ims.valuation.CostMethodPolicyRepository;
import com.railcab.ims.valuation.persistence.mongo.CostMethodPolicyDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class CostMethodPolicyMongoRepositoryAdapter implements CostMethodPolicyRepository {

    private final CostMethodPolicyMongoSpringRepository springRepository;

    CostMethodPolicyMongoRepositoryAdapter(CostMethodPolicyMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CostMethodPolicy save(CostMethodPolicy policy) {
        return toDomain(springRepository.save(toDocument(policy)));
    }

    @Override
    public Optional<CostMethodPolicy> findByLegalEntityId(String legalEntityId) {
        return springRepository.findById(legalEntityId).map(this::toDomain);
    }

    private CostMethodPolicy toDomain(CostMethodPolicyDocument doc) {
        return CostMethodPolicy.builder()
                .legalEntityId(doc.getLegalEntityId())
                .defaultMethod(doc.getDefaultMethod())
                .itemOverrides(doc.getItemOverrides() == null ? new HashMap<>() : new HashMap<>(doc.getItemOverrides()))
                .version(doc.getVersion())
                .build();
    }

    private CostMethodPolicyDocument toDocument(CostMethodPolicy policy) {
        return CostMethodPolicyDocument.builder()
                .legalEntityId(policy.getLegalEntityId())
                .defaultMethod(policy.getDefaultMethod())
                .itemOverrides(policy.getItemOverrides() == null ? new HashMap<>() : new HashMap<>(policy.getItemOverrides()))
                .version(policy.getVersion())
                .build();
    }
}
