package com.railcab.ims.security.rbac.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.security.rbac.Role;
import com.railcab.ims.security.rbac.RoleRepository;
import com.railcab.ims.security.rbac.persistence.jpa.RoleEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class RoleJpaRepositoryAdapter implements RoleRepository {

    private final RoleJpaSpringRepository springRepository;

    RoleJpaRepositoryAdapter(RoleJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Role save(Role role) {
        return toDomain(springRepository.save(toEntity(role)));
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

    private Role toDomain(RoleEntity entity) {
        return Role.builder()
                .id(entity.getId())
                .code(entity.getCode())
                .name(entity.getName())
                .permissions(entity.getPermissions())
                .thresholds(entity.getThresholds())
                .systemRole(entity.isSystemRole())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private RoleEntity toEntity(Role role) {
        return RoleEntity.builder()
                .id(role.getId())
                .code(role.getCode())
                .name(role.getName())
                .permissions(role.getPermissions())
                .thresholds(role.getThresholds())
                .systemRole(role.isSystemRole())
                .version(role.getVersion())
                .audit(toAuditInfoEmbeddable(role.getAudit()))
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
