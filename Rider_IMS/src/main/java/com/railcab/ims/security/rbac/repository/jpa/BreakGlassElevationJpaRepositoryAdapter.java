package com.railcab.ims.security.rbac.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.BreakGlassElevation;
import com.railcab.ims.security.rbac.BreakGlassElevationRepository;
import com.railcab.ims.security.rbac.persistence.jpa.BreakGlassElevationEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class BreakGlassElevationJpaRepositoryAdapter implements BreakGlassElevationRepository {

    private final BreakGlassElevationJpaSpringRepository springRepository;

    BreakGlassElevationJpaRepositoryAdapter(BreakGlassElevationJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public BreakGlassElevation save(BreakGlassElevation elevation) {
        return toDomain(springRepository.save(toEntity(elevation)));
    }

    @Override
    public Optional<BreakGlassElevation> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private BreakGlassElevation toDomain(BreakGlassElevationEntity entity) {
        return BreakGlassElevation.builder()
                .id(entity.getId())
                .actorId(entity.getActorId())
                .permission(entity.getPermission())
                .justification(entity.getJustification())
                .grantedAt(entity.getGrantedAt())
                .expiresAt(entity.getExpiresAt())
                .reviewedBy(entity.getReviewedBy())
                .reviewedAt(entity.getReviewedAt())
                .reviewNotes(entity.getReviewNotes())
                .build();
    }

    private BreakGlassElevationEntity toEntity(BreakGlassElevation elevation) {
        return BreakGlassElevationEntity.builder()
                .id(elevation.getId())
                .actorId(elevation.getActorId())
                .permission(elevation.getPermission())
                .justification(elevation.getJustification())
                .grantedAt(elevation.getGrantedAt())
                .expiresAt(elevation.getExpiresAt())
                .reviewedBy(elevation.getReviewedBy())
                .reviewedAt(elevation.getReviewedAt())
                .reviewNotes(elevation.getReviewNotes())
                .build();
    }
}
