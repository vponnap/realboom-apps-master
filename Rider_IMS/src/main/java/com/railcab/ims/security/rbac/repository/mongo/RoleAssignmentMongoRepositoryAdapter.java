package com.railcab.ims.security.rbac.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.security.rbac.RoleAssignment;
import com.railcab.ims.security.rbac.RoleAssignmentRepository;
import com.railcab.ims.security.rbac.persistence.mongo.RoleAssignmentDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class RoleAssignmentMongoRepositoryAdapter implements RoleAssignmentRepository {

    private final RoleAssignmentMongoSpringRepository springRepository;

    RoleAssignmentMongoRepositoryAdapter(RoleAssignmentMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public RoleAssignment save(RoleAssignment assignment) {
        return toDomain(springRepository.save(toDocument(assignment)));
    }

    @Override
    public Optional<RoleAssignment> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<RoleAssignment> findByUserId(String userId) {
        return springRepository.findByUserId(userId).stream().map(this::toDomain).toList();
    }

    private RoleAssignment toDomain(RoleAssignmentDocument doc) {
        return RoleAssignment.builder()
                .id(doc.getId())
                .userId(doc.getUserId())
                .roleId(doc.getRoleId())
                .scopeEntityIds(doc.getScopeEntityIds())
                .scopeSiteIds(doc.getScopeSiteIds())
                .scopeItemCategoryIds(doc.getScopeItemCategoryIds())
                .effectiveFrom(doc.getEffectiveFrom())
                .effectiveUntil(doc.getEffectiveUntil())
                .delegatedFromUserId(doc.getDelegatedFromUserId())
                .active(doc.isActive())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private RoleAssignmentDocument toDocument(RoleAssignment assignment) {
        return RoleAssignmentDocument.builder()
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
                .audit(toAuditInfoDocument(assignment.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoDocument audit) {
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

    private AuditInfoDocument toAuditInfoDocument(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoDocument.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
