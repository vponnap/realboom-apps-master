package com.railcab.ims.counting.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.counting.CountDocument;
import com.railcab.ims.counting.CountRepository;
import com.railcab.ims.counting.persistence.mongo.CountDocumentMongo;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class CountMongoRepositoryAdapter implements CountRepository {

    private final CountMongoSpringRepository springRepository;

    CountMongoRepositoryAdapter(CountMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public CountDocument save(CountDocument count) {
        return toDomain(springRepository.save(toDocument(count)));
    }

    @Override
    public Optional<CountDocument> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private CountDocument toDomain(CountDocumentMongo doc) {
        return CountDocument.builder()
                .id(doc.getId())
                .legalEntityId(doc.getLegalEntityId())
                .siteId(doc.getSiteId())
                .locationId(doc.getLocationId())
                .itemId(doc.getItemId())
                .state(doc.getState())
                .assignedTo(doc.getAssignedTo())
                .countedBy(doc.getCountedBy())
                .countedQuantity(doc.getCountedQuantity())
                .expectedQuantityAtSubmit(doc.getExpectedQuantityAtSubmit())
                .variance(doc.getVariance())
                .rootCauseCode(doc.getRootCauseCode())
                .approvedBy(doc.getApprovedBy())
                .movementSetId(doc.getMovementSetId())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private CountDocumentMongo toDocument(CountDocument count) {
        return CountDocumentMongo.builder()
                .id(count.getId())
                .legalEntityId(count.getLegalEntityId())
                .siteId(count.getSiteId())
                .locationId(count.getLocationId())
                .itemId(count.getItemId())
                .state(count.getState())
                .assignedTo(count.getAssignedTo())
                .countedBy(count.getCountedBy())
                .countedQuantity(count.getCountedQuantity())
                .expectedQuantityAtSubmit(count.getExpectedQuantityAtSubmit())
                .variance(count.getVariance())
                .rootCauseCode(count.getRootCauseCode())
                .approvedBy(count.getApprovedBy())
                .movementSetId(count.getMovementSetId())
                .version(count.getVersion())
                .audit(toAuditInfoDocument(count.getAudit()))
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
