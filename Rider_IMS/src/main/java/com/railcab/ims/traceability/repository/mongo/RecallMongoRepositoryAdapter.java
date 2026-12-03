package com.railcab.ims.traceability.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.traceability.Recall;
import com.railcab.ims.traceability.RecallRepository;
import com.railcab.ims.traceability.persistence.mongo.RecallDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class RecallMongoRepositoryAdapter implements RecallRepository {

    private final RecallMongoSpringRepository springRepository;

    RecallMongoRepositoryAdapter(RecallMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Recall save(Recall recall) {
        return toDomain(springRepository.save(toDocument(recall)));
    }

    @Override
    public Optional<Recall> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private Recall toDomain(RecallDocument doc) {
        return Recall.builder()
                .id(doc.getId())
                .reason(doc.getReason())
                .lotIds(doc.getLotIds())
                .status(doc.getStatus())
                .openedBy(doc.getOpenedBy())
                .openedAt(doc.getOpenedAt())
                .closedBy(doc.getClosedBy())
                .closedAt(doc.getClosedAt())
                .build();
    }

    private RecallDocument toDocument(Recall recall) {
        return RecallDocument.builder()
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
