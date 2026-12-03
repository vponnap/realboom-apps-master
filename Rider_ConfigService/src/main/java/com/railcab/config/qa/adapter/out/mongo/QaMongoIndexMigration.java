package com.railcab.config.qa.adapter.out.mongo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * Drops the old unique index of the QA runs (environment + job + build) on a MongoDB that already has it: one Jenkins
 * build now publishes a run per workspace, so the new unique index includes the workspace
 * ({@code ux_qa_run_build_ws}, created from {@link QaRunDocument}). The Postgres equivalent is migration V7.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaMongoIndexMigration {
    private static final Logger log = LoggerFactory.getLogger(QaMongoIndexMigration.class);
    static final String OLD_RUN_BUILD_INDEX = "ux_qa_run_build";

    private final MongoTemplate mongo;

    public QaMongoIndexMigration(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Drops the old index when it is there; nothing happens when it is not. Runs once at startup. */
    @PostConstruct
    public void dropOldRunIndex() {
        try {
            mongo.indexOps(QaRunDocument.class).dropIndex(OLD_RUN_BUILD_INDEX);
            log.info("config.qa.mongo-index-dropped name={}", OLD_RUN_BUILD_INDEX);
        } catch (DataAccessException e) {
            log.debug("config.qa.mongo-index-not-present name={}", OLD_RUN_BUILD_INDEX);
        }
    }
}
