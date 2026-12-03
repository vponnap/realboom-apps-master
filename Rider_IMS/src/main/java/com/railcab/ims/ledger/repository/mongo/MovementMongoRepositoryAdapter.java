package com.railcab.ims.ledger.repository.mongo;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.railcab.ims.ledger.Movement;
import com.railcab.ims.ledger.MovementEndpoint;
import com.railcab.ims.ledger.MovementRepository;
import com.railcab.ims.ledger.persistence.mongo.MovementDocument;
import com.railcab.ims.ledger.persistence.mongo.MovementEndpointDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class MovementMongoRepositoryAdapter implements MovementRepository {

    private final MovementMongoSpringRepository springRepository;

    MovementMongoRepositoryAdapter(MovementMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Movement append(Movement movement) {
        return toDomain(springRepository.save(toDocument(movement)));
    }

    @Override
    public List<Movement> findByMovementSetId(String movementSetId) {
        return springRepository.findByMovementSetId(movementSetId).stream().map(this::toDomain).toList();
    }

    @Override
    public Page<Movement> findByBucketKey(String bucketKey, Pageable pageable) {
        return springRepository.findBySource_BucketKeyOrDest_BucketKey(bucketKey, bucketKey, pageable).map(this::toDomain);
    }

    @Override
    public boolean existsByItemId(String itemId) {
        return springRepository.existsBySource_ItemIdOrDest_ItemId(itemId, itemId);
    }

    @Override
    public List<Movement> findByItemIdAndLotOrderByPostedAtAsc(String itemId, String lot) {
        return springRepository.findByItemAndLot(itemId, lot, org.springframework.data.domain.Sort.by("postedAt").ascending())
                .stream().map(this::toDomain).toList();
    }

    private Movement toDomain(MovementDocument d) {
        return Movement.builder()
                .id(d.getId())
                .movementSetId(d.getMovementSetId())
                .postedAt(d.getPostedAt())
                .effectiveDate(d.getEffectiveDate())
                .source(toEndpoint(d.getSource()))
                .dest(toEndpoint(d.getDest()))
                .quantity(d.getQuantity())
                .reasonCode(d.getReasonCode())
                .documentRef(d.getDocumentRef())
                .unitCost(d.getUnitCost())
                .currency(d.getCurrency())
                .actorId(d.getActorId())
                .deviceId(d.getDeviceId())
                .reversalOf(d.getReversalOf())
                .build();
    }

    private MovementEndpoint toEndpoint(MovementEndpointDocument e) {
        return MovementEndpoint.builder()
                .systemBucket(e.getSystemBucket())
                .legalEntityId(e.getLegalEntityId())
                .siteId(e.getSiteId())
                .locationId(e.getLocationId())
                .itemId(e.getItemId())
                .lot(e.getLot())
                .serial(e.getSerial())
                .ownership(e.getOwnership())
                .status(e.getStatus())
                .build();
    }

    private MovementDocument toDocument(Movement m) {
        return MovementDocument.builder()
                .id(m.getId())
                .movementSetId(m.getMovementSetId())
                .postedAt(m.getPostedAt())
                .effectiveDate(m.getEffectiveDate())
                .source(toEndpointDocument(m.getSource()))
                .dest(toEndpointDocument(m.getDest()))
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

    private MovementEndpointDocument toEndpointDocument(MovementEndpoint e) {
        return MovementEndpointDocument.builder()
                .systemBucket(e.getSystemBucket())
                .legalEntityId(e.getLegalEntityId())
                .siteId(e.getSiteId())
                .locationId(e.getLocationId())
                .itemId(e.getItemId())
                .lot(e.getLot())
                .serial(e.getSerial())
                .ownership(e.getOwnership())
                .status(e.getStatus())
                .bucketKey(e.bucketKey())
                .build();
    }
}
