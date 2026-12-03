package com.railcab.reports.archival.service;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalCorrectionResponse;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.validation.spec.CompositeValidationSpecification;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.archival.ArchivalCorrectionCollectionSpecification;
import com.railcab.reports.validation.spec.archival.ArchivalCorrectionFieldsSpecification;
import com.railcab.reports.validation.spec.archival.ArchivalCorrectionIdSpecification;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ArchivalCorrectionService {

    public static final String CORRECTION_COLLECTION = "archival_corrections";
    private static final CompositeValidationSpecification<ArchivalCorrectionRequest> CORRECTION_REQUEST_SPEC =
            new CompositeValidationSpecification<>(List.of(
                    new ArchivalCorrectionCollectionSpecification(),
                    new ArchivalCorrectionIdSpecification(),
                    new ArchivalCorrectionFieldsSpecification()
            ));

    @Qualifier("archiveMongoTemplate")
    private final ObjectProvider<MongoTemplate> archiveMongoTemplateProvider;

    private final ArchivalRetrievalService archivalRetrievalService;

    // Archival is optional (archival.enabled, off by default) -- ArchiveMongoConfig doesn't build
    // this bean at all when disabled, so fail with a clear message instead of an NPE.
    private MongoTemplate archiveTemplate() {
        MongoTemplate template = archiveMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- archive database is not configured.");
        }
        return template;
    }

    public ArchivalCorrectionResponse createCorrection(ArchivalCorrectionRequest request, String correctedBy) {
        ValidationFailure validationFailure = CORRECTION_REQUEST_SPEC.validate(request).orElse(null);
        if (validationFailure != null) {
            throw new IllegalArgumentException(validationFailure.message());
        }

        ArchivalRetrieveResponse source = archivalRetrievalService.retrieveById(request.getCollectionName(), request.getId());
        if (source.getTier() == ArchivalTier.NOT_FOUND) {
            throw new IllegalArgumentException("Source record not found for correction");
        }

        if (source.getTier() == ArchivalTier.HOT) {
            throw new IllegalArgumentException("HOT data must be updated via existing business update APIs");
        }

        int nextVersion = resolveNextCorrectionVersion(request.getCollectionName(), request.getId());

        String correctionId = UUID.randomUUID().toString();
        Instant now = Instant.now();

        Document doc = new Document();
        doc.put("_id", correctionId);
        doc.put("collectionName", request.getCollectionName());
        doc.put("documentId", request.getId());
        doc.put("tierAtCorrection", source.getTier().name());
        doc.put("correctionVersion", nextVersion);
        doc.put("correctedFields", request.getCorrectedFields());
        doc.put("reason", request.getReason());
        doc.put("correctedBy", correctedBy);
        doc.put("correctedAt", now);
        doc.put("active", true);

        archiveTemplate().save(doc, CORRECTION_COLLECTION);

        return ArchivalCorrectionResponse.builder()
                .correctionId(correctionId)
                .collectionName(request.getCollectionName())
                .id(request.getId())
                .correctionVersion(nextVersion)
                .tierAtCorrection(source.getTier())
                .reason(request.getReason())
                .correctedBy(correctedBy)
                .correctedAt(now)
                .build();
    }

    public List<Document> getCorrectionHistory(String collectionName, String id) {
        Query q = new Query(Criteria.where("collectionName").is(collectionName)
                .and("documentId").is(id))
                .with(Sort.by(Sort.Direction.DESC, "correctionVersion"));

        return archiveTemplate().find(q, Document.class, CORRECTION_COLLECTION);
    }

    public Document applyLatestCorrection(String collectionName, String id, Document sourceDocument) {
        Query q = new Query(Criteria.where("collectionName").is(collectionName)
                .and("documentId").is(id)
                .and("active").is(true))
                .with(Sort.by(Sort.Direction.DESC, "correctionVersion"))
                .limit(1);

        Document correction = archiveTemplate().findOne(q, Document.class, CORRECTION_COLLECTION);
        if (correction == null) {
            return sourceDocument;
        }

        Object raw = correction.get("correctedFields");
        if (!(raw instanceof Map<?, ?> correctedFields)) {
            return sourceDocument;
        }

        for (Map.Entry<?, ?> e : correctedFields.entrySet()) {
            if (e.getKey() == null) {
                continue;
            }
            sourceDocument.put(String.valueOf(e.getKey()), e.getValue());
        }

        sourceDocument.put("_correctionVersion", correction.get("correctionVersion"));
        sourceDocument.put("_correctedAt", correction.get("correctedAt"));
        sourceDocument.put("_correctedBy", correction.get("correctedBy"));

        return sourceDocument;
    }

    private int resolveNextCorrectionVersion(String collectionName, String id) {
        Query q = new Query(Criteria.where("collectionName").is(collectionName)
                .and("documentId").is(id))
                .with(Sort.by(Sort.Direction.DESC, "correctionVersion"))
                .limit(1);

        Document latest = archiveTemplate().findOne(q, Document.class, CORRECTION_COLLECTION);
        if (latest == null || latest.getInteger("correctionVersion") == null) {
            return 1;
        }

        return latest.getInteger("correctionVersion") + 1;
    }
}
