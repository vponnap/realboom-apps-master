package com.railcab.ims.traceability.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.traceability.Recall;
import com.railcab.ims.traceability.RecallRepository;
import com.railcab.ims.traceability.persistence.jpa.RecallEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class RecallJpaRepositoryAdapter implements RecallRepository {

    private final RecallJpaSpringRepository springRepository;

    RecallJpaRepositoryAdapter(RecallJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Recall save(Recall recall) {
        return toDomain(springRepository.save(toEntity(recall)));
    }

    @Override
    public Optional<Recall> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private Recall toDomain(RecallEntity entity) {
        return Recall.builder()
                .id(entity.getId())
                .reason(entity.getReason())
                .lotIds(entity.getLotIds())
                .status(entity.getStatus())
                .openedBy(entity.getOpenedBy())
                .openedAt(entity.getOpenedAt())
                .closedBy(entity.getClosedBy())
                .closedAt(entity.getClosedAt())
                .build();
    }

    private RecallEntity toEntity(Recall recall) {
        return RecallEntity.builder()
                .id(recall.getId())
                .reason(recall.getReason())
                .lotIds(recall.getLotIds())
                .status(recall.getStatus())
                .openedBy(recall.getOpenedBy())
                .openedAt(recall.getOpenedAt())
                .closedBy(recall.getClosedBy())
                .closedAt(recall.getClosedAt())
                .build();
    }
}
