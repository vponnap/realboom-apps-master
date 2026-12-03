package com.railcab.ims.ledger.repository.jpa;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.railcab.ims.ledger.Movement;
import com.railcab.ims.ledger.MovementEndpoint;
import com.railcab.ims.ledger.MovementRepository;
import com.railcab.ims.ledger.persistence.jpa.MovementEntity;

import java.util.List;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class MovementJpaRepositoryAdapter implements MovementRepository {

    private final MovementJpaSpringRepository springRepository;

    MovementJpaRepositoryAdapter(MovementJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Movement append(Movement movement) {
        // BR-001: only ever called with a brand-new id — never used to update an existing row.
        return toDomain(springRepository.save(toEntity(movement)));
    }

    @Override
    public List<Movement> findByMovementSetId(String movementSetId) {
        return springRepository.findByMovementSetId(movementSetId).stream().map(this::toDomain).toList();
    }

    @Override
    public Page<Movement> findByBucketKey(String bucketKey, Pageable pageable) {
        return springRepository.findByBucketKey(bucketKey, pageable).map(this::toDomain);
    }

    @Override
    public boolean existsByItemId(String itemId) {
        return springRepository.existsBySourceItemIdOrDestItemId(itemId, itemId);
    }

    @Override
    public List<Movement> findByItemIdAndLotOrderByPostedAtAsc(String itemId, String lot) {
        return springRepository.findByItemIdAndLotOrderByPostedAtAsc(itemId, lot).stream().map(this::toDomain).toList();
    }

    private Movement toDomain(MovementEntity e) {
        return Movement.builder()
                .id(e.getId())
                .movementSetId(e.getMovementSetId())
                .postedAt(e.getPostedAt())
                .effectiveDate(e.getEffectiveDate())
                .source(MovementEndpoint.builder()
                        .systemBucket(e.getSourceSystemBucket())
                        .legalEntityId(e.getSourceLegalEntityId())
                        .siteId(e.getSourceSiteId())
                        .locationId(e.getSourceLocationId())
                        .itemId(e.getSourceItemId())
                        .lot(e.getSourceLot())
                        .serial(e.getSourceSerial())
                        .ownership(e.getSourceOwnership())
                        .status(e.getSourceStatus())
                        .build())
                .dest(MovementEndpoint.builder()
                        .systemBucket(e.getDestSystemBucket())
                        .legalEntityId(e.getDestLegalEntityId())
                        .siteId(e.getDestSiteId())
                        .locationId(e.getDestLocationId())
                        .itemId(e.getDestItemId())
                        .lot(e.getDestLot())
                        .serial(e.getDestSerial())
                        .ownership(e.getDestOwnership())
                        .status(e.getDestStatus())
                        .build())
                .quantity(e.getQuantity())
                .reasonCode(e.getReasonCode())
                .documentRef(e.getDocumentRef())
                .unitCost(e.getUnitCost())
                .currency(e.getCurrency())
                .actorId(e.getActorId())
                .deviceId(e.getDeviceId())
                .reversalOf(e.getReversalOf())
                .build();
    }

    private MovementEntity toEntity(Movement m) {
        MovementEndpoint s = m.getSource();
        MovementEndpoint d = m.getDest();
        return MovementEntity.builder()
                .id(m.getId())
                .movementSetId(m.getMovementSetId())
                .postedAt(m.getPostedAt())
                .effectiveDate(m.getEffectiveDate())
                .sourceSystemBucket(s.getSystemBucket())
                .sourceLegalEntityId(s.getLegalEntityId())
                .sourceSiteId(s.getSiteId())
                .sourceLocationId(s.getLocationId())
                .sourceItemId(s.getItemId())
                .sourceLot(s.getLot())
                .sourceSerial(s.getSerial())
                .sourceOwnership(s.getOwnership())
                .sourceStatus(s.getStatus())
                .sourceBucketKey(s.bucketKey())
                .destSystemBucket(d.getSystemBucket())
                .destLegalEntityId(d.getLegalEntityId())
                .destSiteId(d.getSiteId())
                .destLocationId(d.getLocationId())
                .destItemId(d.getItemId())
                .destLot(d.getLot())
                .destSerial(d.getSerial())
                .destOwnership(d.getOwnership())
                .destStatus(d.getStatus())
                .destBucketKey(d.bucketKey())
                .quantity(m.getQuantity())
                .reasonCode(m.getReasonCode())
                .documentRef(m.getDocumentRef())
                .unitCost(m.getUnitCost())
                .currency(m.getCurrency())
                .actorId(m.getActorId())
                .deviceId(m.getDeviceId())
                .reversalOf(m.getReversalOf())
                .build();
    }
}
