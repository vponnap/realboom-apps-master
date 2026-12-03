package com.railcab.reports.archival.service;

import com.railcab.reports.archival.config.ArchivalProperties;
import com.railcab.reports.archival.model.ArchivalExecutionResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MongoArchivalService {

    @Qualifier("hotMongoTemplate")
    private final ObjectProvider<MongoTemplate> hotMongoTemplateProvider;

    @Qualifier("archiveMongoTemplate")
    private final ObjectProvider<MongoTemplate> archiveMongoTemplateProvider;

    private final ArchivalProperties archivalProperties;
    private final ColdStorageService coldStorageService;

    // Only called after the archivalProperties.isEnabled() early-return below, at which point
    // Hot/ArchiveMongoConfig are guaranteed to have built these beans (same archival.enabled flag
    // gates both) -- getIfAvailable() here is just defensive, not expected to actually be null.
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
     * Executes the full archival workflow for all configured collections.
     *
     * Workflow per collection:
     * 1) Move older records from HOT DB to WARM DB
     * 2) Move older records from WARM DB to COLD (S3 + manifest)
     */
    public ArchivalExecutionResult runArchivalNow() {
        Instant startedAt = Instant.now();

        if (!archivalProperties.isEnabled()) {
            return ArchivalExecutionResult.builder()
                    .skipped(true)
                    .message("Archival is disabled")
                    .startedAt(startedAt)
                    .endedAt(Instant.now())
                    .build();
        }

        if (archivalProperties.getCollections() == null || archivalProperties.getCollections().isEmpty()) {
            return ArchivalExecutionResult.builder()
                    .skipped(true)
                    .message("No archival collections configured")
                    .startedAt(startedAt)
                    .endedAt(Instant.now())
                    .build();
        }

        long hotToWarmTotal = 0;
        long warmToColdTotal = 0;
        long failedTotal = 0;

        for (ArchivalProperties.CollectionPolicy policy : archivalProperties.getCollections()) {
            if (policy.getName() == null || policy.getDateField() == null) {
                continue;
            }

            String collection = policy.getName();
            String dateField = policy.getDateField();
            int hotRetentionDays = resolveHotRetentionDays(policy);
            int warmRetentionDays = resolveWarmRetentionDays(policy);
            Instant collectionHotCutoff = Instant.now().minus(hotRetentionDays, ChronoUnit.DAYS);
            Instant collectionWarmCutoff = Instant.now().minus(warmRetentionDays, ChronoUnit.DAYS);

            if (isHotToWarmEnabled(policy)) {
                MoveResult hotToWarm = moveHotToWarm(collection, dateField, collectionHotCutoff);
                hotToWarmTotal += hotToWarm.moved;
                failedTotal += hotToWarm.failed;
            } else {
                log.info("HOT->WARM archival disabled by policy for collection={}", collection);
            }

            if (isWarmToColdEnabled(policy)) {
                MoveResult warmToCold = moveWarmToCold(collection, dateField, collectionWarmCutoff);
                warmToColdTotal += warmToCold.moved;
                failedTotal += warmToCold.failed;
            } else {
                log.info("WARM->COLD archival disabled by policy for collection={}", collection);
            }
        }

        return ArchivalExecutionResult.builder()
                .skipped(false)
                .message("Archival execution completed")
                .startedAt(startedAt)
                .endedAt(Instant.now())
                .hotToWarmMoved(hotToWarmTotal)
                .warmToColdMoved(warmToColdTotal)
                .failed(failedTotal)
                .build();
    }

    private MoveResult moveHotToWarm(String collectionName, String dateField, Instant hotCutoff) {
        long moved = 0;
        long failed = 0;
        int batchSize = archivalProperties.getBatchSize();

        while (true) {
            // Read a deterministic, oldest-first batch to avoid skipping records.
            Query query = new Query(Criteria.where(dateField).lt(Date.from(hotCutoff)))
                    .with(Sort.by(Sort.Direction.ASC, dateField))
                    .limit(batchSize);

            List<Document> candidates = hotTemplate().find(query, Document.class, collectionName);
            if (candidates.isEmpty()) {
                break;
            }

            List<Object> successIds = new ArrayList<>();
            for (Document doc : candidates) {
                try {
                    // Lightweight markers for audit/debug visibility in warm tier.
                    doc.put("_archivalTier", "WARM");
                    doc.put("_archivedAt", Instant.now());
                    archiveTemplate().save(doc, collectionName);
                    successIds.add(doc.get("_id"));
                    moved++;
                } catch (Exception ex) {
                    failed++;
                    log.error("HOT->WARM archival failed for collection={} id={}", collectionName, doc.get("_id"), ex);
                }
            }

            if (!successIds.isEmpty()) {
                // Delete from HOT only after successful save to WARM.
                Query deleteHot = new Query(Criteria.where("_id").in(successIds));
                hotTemplate().remove(deleteHot, collectionName);
            }

            if (candidates.size() < batchSize) {
                break;
            }
        }

        return new MoveResult(moved, failed);
    }

    private MoveResult moveWarmToCold(String collectionName, String dateField, Instant warmCutoff) {
        long moved = 0;
        long failed = 0;
        int batchSize = archivalProperties.getBatchSize();

        while (true) {
            // Pull warm candidates older than warm retention window.
            Query query = new Query(Criteria.where(dateField).lt(Date.from(warmCutoff)))
                    .with(Sort.by(Sort.Direction.ASC, dateField))
                    .limit(batchSize);

            List<Document> candidates = archiveTemplate().find(query, Document.class, collectionName);
            if (candidates.isEmpty()) {
                break;
            }

            List<Object> successIds = new ArrayList<>();
            for (Document doc : candidates) {
                try {
                    // Persist to COLD storage first (S3 + manifest).
                    coldStorageService.storeColdDocument(collectionName, doc);
                    successIds.add(doc.get("_id"));
                    moved++;
                } catch (Exception ex) {
                    failed++;
                    log.error("WARM->COLD archival failed for collection={} id={}", collectionName, doc.get("_id"), ex);
                }
            }

            if (!successIds.isEmpty()) {
                // Remove from WARM only when COLD persistence succeeded.
                Query deleteWarm = new Query(Criteria.where("_id").in(successIds));
                archiveTemplate().remove(deleteWarm, collectionName);
            }

            if (candidates.size() < batchSize) {
                break;
            }
        }

        return new MoveResult(moved, failed);
    }

    private record MoveResult(long moved, long failed) {
    }

    private int resolveHotRetentionDays(ArchivalProperties.CollectionPolicy policy) {
        if (policy.getHotRetentionDays() != null && policy.getHotRetentionDays() > 0) {
            return policy.getHotRetentionDays();
        }
        return archivalProperties.getHotRetentionDays();
    }

    private int resolveWarmRetentionDays(ArchivalProperties.CollectionPolicy policy) {
        if (policy.getWarmRetentionDays() != null && policy.getWarmRetentionDays() > 0) {
            return policy.getWarmRetentionDays();
        }
        return archivalProperties.getWarmRetentionDays();
    }

    private boolean isHotToWarmEnabled(ArchivalProperties.CollectionPolicy policy) {
        return policy.getHotToWarmEnabled() == null || policy.getHotToWarmEnabled();
    }

    private boolean isWarmToColdEnabled(ArchivalProperties.CollectionPolicy policy) {
        return policy.getWarmToColdEnabled() == null || policy.getWarmToColdEnabled();
    }
}
