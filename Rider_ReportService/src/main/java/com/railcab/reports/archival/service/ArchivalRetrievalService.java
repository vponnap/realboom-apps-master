package com.railcab.reports.archival.service;

import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArchivalRetrievalService {

    @Qualifier("hotMongoTemplate")
    private final ObjectProvider<MongoTemplate> hotMongoTemplateProvider;

    @Qualifier("archiveMongoTemplate")
    private final ObjectProvider<MongoTemplate> archiveMongoTemplateProvider;

    private final ColdStorageService coldStorageService;

    // Archival is optional (archival.enabled, off by default) -- Hot/ArchiveMongoConfig don't
    // build these beans at all when disabled, so fail with a clear message instead of an NPE.
    private MongoTemplate hotTemplate() {
        MongoTemplate template = hotMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- hot database is not configured.");
        }
        return template;
    }

    private MongoTemplate archiveTemplate() {
        MongoTemplate template = archiveMongoTemplateProvider.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException("Archival is disabled (archival.enabled=false) -- archive database is not configured.");
        }
        return template;
    }

    /**
     * Retrieval order is tiered for fastest access:
     * HOT -> WARM -> COLD.
     * This is read-only retrieval; no restore/rehydration into HOT is performed.
     */
    public ArchivalRetrieveResponse retrieveById(String collectionName, String id) {
        Document hot = hotTemplate().findById(id, Document.class, collectionName);
        if (hot != null) {
            return ArchivalRetrieveResponse.builder()
                    .collectionName(collectionName)
                    .id(id)
                    .tier(ArchivalTier.HOT)
                    .restoredToHot(false)
                    .document(hot)
                    .build();
        }

        Document warm = archiveTemplate().findById(id, Document.class, collectionName);
        if (warm != null) {
            return ArchivalRetrieveResponse.builder()
                    .collectionName(collectionName)
                    .id(id)
                    .tier(ArchivalTier.WARM)
                    .restoredToHot(false)
                    .document(warm)
                    .build();
        }

        Optional<Document> cold = coldStorageService.fetchColdDocument(collectionName, id);
        if (cold.isPresent()) {
            return ArchivalRetrieveResponse.builder()
                    .collectionName(collectionName)
                    .id(id)
                    .tier(ArchivalTier.COLD)
                    .restoredToHot(false)
                    .document(cold.get())
                    .build();
        }

        return ArchivalRetrieveResponse.builder()
                .collectionName(collectionName)
                .id(id)
                .tier(ArchivalTier.NOT_FOUND)
                .restoredToHot(false)
                .document(null)
                .build();
    }
}
