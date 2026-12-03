package com.railcab.ims.ledger.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.ledger.MovementSet;
import com.railcab.ims.ledger.MovementSetRepository;
import com.railcab.ims.ledger.persistence.jpa.MovementSetEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class MovementSetJpaRepositoryAdapter implements MovementSetRepository {

    private final MovementSetJpaSpringRepository springRepository;

    MovementSetJpaRepositoryAdapter(MovementSetJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public MovementSet save(MovementSet movementSet) {
        return toDomain(springRepository.save(toEntity(movementSet)));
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

    private MovementSet toDomain(MovementSetEntity e) {
        return MovementSet.builder()
                .id(e.getId())
                .idempotencyKey(e.getIdempotencyKey())
                .postedAt(e.getPostedAt())
                .actorId(e.getActorId())
                .reversalOfSetId(e.getReversalOfSetId())
                .build();
    }

    private MovementSetEntity toEntity(MovementSet s) {
        return MovementSetEntity.builder()
                .id(s.getId())
                .idempotencyKey(s.getIdempotencyKey())
                .postedAt(s.getPostedAt())
                .actorId(s.getActorId())
                .reversalOfSetId(s.getReversalOfSetId())
                .build();
    }
}
