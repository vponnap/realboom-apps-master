package com.railcab.ims.security.rbac.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.security.rbac.Role;
import com.railcab.ims.security.rbac.RoleRepository;
import com.railcab.ims.security.rbac.persistence.mongo.RoleDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class RoleMongoRepositoryAdapter implements RoleRepository {

    private final RoleMongoSpringRepository springRepository;

    RoleMongoRepositoryAdapter(RoleMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Role save(Role role) {
        return toDomain(springRepository.save(toDocument(role)));
    }

    @Override
    public Optional<Role> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<Role> findByCodeIgnoreCase(String code) {
        return springRepository.findByCodeIgnoreCase(code).map(this::toDomain);
    }

    @Override
    public boolean existsByCodeIgnoreCase(String code) {
        return springRepository.existsByCodeIgnoreCase(code);
    }

    @Override
    public List<Role> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private Role toDomain(RoleDocument doc) {
        return Role.builder()
                .id(doc.getId())
                .code(doc.getCode())
                .name(doc.getName())
                .permissions(doc.getPermissions())
                .thresholds(doc.getThresholds())
                .systemRole(doc.isSystemRole())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private RoleDocument toDocument(Role role) {
        return RoleDocument.builder()
                .id(role.getId())
                .code(role.getCode())
                .name(role.getName())
                .permissions(role.getPermissions())
                .thresholds(role.getThresholds())
                .systemRole(role.isSystemRole())
                .version(role.getVersion())
                .audit(toAuditInfoDocument(role.getAudit()))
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
