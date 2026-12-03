package com.railcab.ims.ledger.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.ledger.MovementSet;
import com.railcab.ims.ledger.MovementSetRepository;
import com.railcab.ims.ledger.persistence.mongo.MovementSetDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class MovementSetMongoRepositoryAdapter implements MovementSetRepository {

    private final MovementSetMongoSpringRepository springRepository;

    MovementSetMongoRepositoryAdapter(MovementSetMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public MovementSet save(MovementSet movementSet) {
        return toDomain(springRepository.save(toDocument(movementSet)));
    }

    @Override
    public Optional<MovementSet> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<MovementSet> findByIdempotencyKey(String idempotencyKey) {
        return springRepository.findByIdempotencyKey(idempotencyKey).map(this::toDomain);
    }

    @Override
    public Optional<MovementSet> findByReversalOfSetId(String reversalOfSetId) {
        return springRepository.findByReversalOfSetId(reversalOfSetId).map(this::toDomain);
    }

    private MovementSet toDomain(MovementSetDocument d) {
        return MovementSet.builder()
                .id(d.getId())
                .idempotencyKey(d.getIdempotencyKey())
                .postedAt(d.getPostedAt())
                .actorId(d.getActorId())
                .reversalOfSetId(d.getReversalOfSetId())
                .build();
    }

    private MovementSetDocument toDocument(MovementSet s) {
        return MovementSetDocument.builder()
                .id(s.getId())
                .idempotencyKey(s.getIdempotencyKey())
                .postedAt(s.getPostedAt())
                .actorId(s.getActorId())
                .reversalOfSetId(s.getReversalOfSetId())
                .build();
    }
}
