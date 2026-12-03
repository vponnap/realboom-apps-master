package com.railcab.searchsync.adapter.out.metadata;

import com.railcab.searchsync.domain.store.RejectedRecord;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rejected records in the batch metadata database ({@code searchsync_rejected}). Each write runs in its own transaction,
 * so a rejection survives the rollback of the chunk that produced it.
 */
public final class JdbcRejectedRecordStore implements RejectedRecordStore {

    private static final int MAX_KEY = 1024;

    private final JdbcClient jdbc;
    private final TransactionTemplate independent;

    public JdbcRejectedRecordStore(JdbcClient jdbc, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        this.independent = new TransactionTemplate(transactions);
        this.independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void record(RejectedRecord rejected) {
        String key = rejected.key() == null ? null
                : rejected.key().length() > MAX_KEY ? rejected.key().substring(0, MAX_KEY) : rejected.key();
        independent.executeWithoutResult(status -> jdbc.sql("INSERT INTO searchsync_rejected "
                        + "(run_id, job_name, model, source_key, stage, reason, created_at) "
                        + "VALUES (:run, :job, :model, :key, :stage, :reason, :at)")
                .param("run", rejected.runId()).param("job", rejected.job()).param("model", rejected.model())
                .param("key", key).param("stage", rejected.stage()).param("reason", rejected.reason())
                .param("at", OffsetDateTime.ofInstant(rejected.at(), ZoneOffset.UTC)).update());
    }

    @Override
    public long countForRun(String runId) {
        return jdbc.sql("SELECT COUNT(*) FROM searchsync_rejected WHERE run_id = :run").param("run", runId)
                .query(Long.class).single();
    }

    @Override
    public int purgeOlderThan(Instant cutoff) {
        return independent.execute(status -> jdbc.sql("DELETE FROM searchsync_rejected WHERE created_at < :cutoff")
                .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC)).update());
    }
}
