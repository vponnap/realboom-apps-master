package com.railcab.train.config;

import com.railcab.train.commission.persistence.mongo.TrainClassCommissionDocument;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.stereotype.Component;

/**
 * Drops index definitions that organizations made obsolete. Class commission rates used to be unique by class code
 * alone; they are now unique per class code and organization (compound index on the document), so the old unique index
 * must go or it would reject an organization's own rate for a class that already has a shared one. Spring Data creates
 * new indexes but never removes old ones, hence this one-off step; it does nothing once the index is gone.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoLegacyIndexCleanup {

    private static final Logger log = LoggerFactory.getLogger(MongoLegacyIndexCleanup.class);

    /** The unique index on the class code alone, replaced by the compound per-organization index. */
    static final String LEGACY_COMMISSION_CLASS_INDEX = "uk_train_class_commissions_class_code";

    private final MongoTemplate mongo;

    /** @param mongo the template of the service's database */
    public MongoLegacyIndexCleanup(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Runs once the application is up. */
    @EventListener(ApplicationReadyEvent.class)
    public void dropLegacyIndexes() {
        try {
            var indexes = mongo.indexOps(TrainClassCommissionDocument.class);
            boolean present = indexes.getIndexInfo().stream().map(IndexInfo::getName)
                    .anyMatch(LEGACY_COMMISSION_CLASS_INDEX::equals);
            if (present) {
                indexes.dropIndex(LEGACY_COMMISSION_CLASS_INDEX);
                log.info("train.mongo.legacy-index-dropped index={}", LEGACY_COMMISSION_CLASS_INDEX);
            }
        } catch (RuntimeException e) {
            log.warn("train.mongo.legacy-index-cleanup-failed index={} reason={}", LEGACY_COMMISSION_CLASS_INDEX,
                    e.getClass().getSimpleName());
        }
    }
}
