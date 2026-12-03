package com.railcab.ims.security.rbac.repository.jpa;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.SoDRule;
import com.railcab.ims.security.rbac.SoDRuleRepository;
import com.railcab.ims.security.rbac.persistence.jpa.SoDRuleEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class SoDRuleJpaRepositoryAdapter implements SoDRuleRepository {

    private final SoDRuleJpaSpringRepository springRepository;

    SoDRuleJpaRepositoryAdapter(SoDRuleJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SoDRule save(SoDRule rule) {
        return toDomain(springRepository.save(toEntity(rule)));
    }

    @Override
    public List<SoDRule> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private SoDRule toDomain(SoDRuleEntity entity) {
        return SoDRule.builder()
                .id(entity.getId())
                .roleCodeA(entity.getRoleCodeA())
                .roleCodeB(entity.getRoleCodeB())
                .hardBlock(entity.isHardBlock())
                .build();
    }

    private SoDRuleEntity toEntity(SoDRule rule) {
        return SoDRuleEntity.builder()
                .id(rule.getId())
                .roleCodeA(rule.getRoleCodeA())
                .roleCodeB(rule.getRoleCodeB())
                .hardBlock(rule.isHardBlock())
                .build();
    }
}
