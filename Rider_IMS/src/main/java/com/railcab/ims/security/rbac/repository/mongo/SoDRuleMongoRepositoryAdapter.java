package com.railcab.ims.security.rbac.repository.mongo;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.SoDRule;
import com.railcab.ims.security.rbac.SoDRuleRepository;
import com.railcab.ims.security.rbac.persistence.mongo.SoDRuleDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class SoDRuleMongoRepositoryAdapter implements SoDRuleRepository {

    private final SoDRuleMongoSpringRepository springRepository;

    SoDRuleMongoRepositoryAdapter(SoDRuleMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SoDRule save(SoDRule rule) {
        return toDomain(springRepository.save(toDocument(rule)));
    }

    @Override
    public List<SoDRule> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private SoDRule toDomain(SoDRuleDocument doc) {
        return SoDRule.builder()
                .id(doc.getId())
                .roleCodeA(doc.getRoleCodeA())
                .roleCodeB(doc.getRoleCodeB())
                .hardBlock(doc.isHardBlock())
                .build();
    }

    private SoDRuleDocument toDocument(SoDRule rule) {
        return SoDRuleDocument.builder()
                .id(rule.getId())
                .roleCodeA(rule.getRoleCodeA())
                .roleCodeB(rule.getRoleCodeB())
                .hardBlock(rule.isHardBlock())
                .build();
    }
}
