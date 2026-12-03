package com.railcab.ims.security.rbac.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.security.rbac.RoleAssignment;
import com.railcab.ims.security.rbac.RoleAssignmentRepository;
import com.railcab.ims.security.rbac.persistence.jpa.RoleAssignmentEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class RoleAssignmentJpaRepositoryAdapter implements RoleAssignmentRepository {

    private final RoleAssignmentJpaSpringRepository springRepository;

    RoleAssignmentJpaRepositoryAdapter(RoleAssignmentJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public RoleAssignment save(RoleAssignment assignment) {
        return toDomain(springRepository.save(toEntity(assignment)));
    }

    @Override
    public Optional<RoleAssignment> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<RoleAssignment> findByUserId(String userId) {
        return springRepository.findByUserId(userId).stream().map(this::toDomain).toList();
    }

    private RoleAssignment toDomain(RoleAssignmentEntity entity) {
        return RoleAssignment.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .roleId(entity.getRoleId())
                .scopeEntityIds(entity.getScopeEntityIds())
                .scopeSiteIds(entity.getScopeSiteIds())
                .scopeItemCategoryIds(entity.getScopeItemCategoryIds())
                .effectiveFrom(entity.getEffectiveFrom())
                .effectiveUntil(entity.getEffectiveUntil())
                .delegatedFromUserId(entity.getDelegatedFromUserId())
                .active(entity.isActive())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private RoleAssignmentEntity toEntity(RoleAssignment assignment) {
        return RoleAssignmentEntity.builder()
                .id(assignment.getId())
                .userId(assignment.getUserId())
                .roleId(assignment.getRoleId())
                .scopeEntityIds(assignment.getScopeEntityIds())
                .scopeSiteIds(assignment.getScopeSiteIds())
                .scopeItemCategoryIds(assignment.getScopeItemCategoryIds())
                .effectiveFrom(assignment.getEffectiveFrom())
                .effectiveUntil(assignment.getEffectiveUntil())
                .delegatedFromUserId(assignment.getDelegatedFromUserId())
                .active(assignment.isActive())
                .version(assignment.getVersion())
                .audit(toAuditInfoEmbeddable(assignment.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoEmbeddable audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfo.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }

    private AuditInfoEmbeddable toAuditInfoEmbeddable(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoEmbeddable.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
