package com.railcab.ims.security.rbac.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.security.rbac.BreakGlassElevation;
import com.railcab.ims.security.rbac.BreakGlassElevationRepository;
import com.railcab.ims.security.rbac.persistence.mongo.BreakGlassElevationDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class BreakGlassElevationMongoRepositoryAdapter implements BreakGlassElevationRepository {

    private final BreakGlassElevationMongoSpringRepository springRepository;

    BreakGlassElevationMongoRepositoryAdapter(BreakGlassElevationMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public BreakGlassElevation save(BreakGlassElevation elevation) {
        return toDomain(springRepository.save(toDocument(elevation)));
    }

    @Override
    public Optional<BreakGlassElevation> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private BreakGlassElevation toDomain(BreakGlassElevationDocument doc) {
        return BreakGlassElevation.builder()
                .id(doc.getId())
                .actorId(doc.getActorId())
                .permission(doc.getPermission())
                .justification(doc.getJustification())
                .grantedAt(doc.getGrantedAt())
                .expiresAt(doc.getExpiresAt())
                .reviewedBy(doc.getReviewedBy())
                .reviewedAt(doc.getReviewedAt())
                .reviewNotes(doc.getReviewNotes())
                .build();
    }

    private BreakGlassElevationDocument toDocument(BreakGlassElevation elevation) {
        return BreakGlassElevationDocument.builder()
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
