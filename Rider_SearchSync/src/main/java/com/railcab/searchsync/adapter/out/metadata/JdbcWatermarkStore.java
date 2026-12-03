package com.railcab.searchsync.adapter.out.metadata;

import com.railcab.searchsync.domain.store.WatermarkStore;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Watermarks in the batch metadata database ({@code searchsync_watermark}). */
public final class JdbcWatermarkStore implements WatermarkStore {

    private final JdbcClient jdbc;
    private final Clock clock;

    public JdbcWatermarkStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<Instant> find(String job, String scope) {
        return jdbc.sql("SELECT watermark FROM searchsync_watermark WHERE job_name = :job AND scope = :scope")
                .param("job", job).param("scope", scope)
                .query((rs, row) -> rs.getObject(1, OffsetDateTime.class).toInstant()).optional();
    }

    @Override
    public void save(String job, String scope, Instant watermark, String runId) {
        OffsetDateTime mark = OffsetDateTime.ofInstant(watermark, ZoneOffset.UTC);
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        int updated = jdbc.sql("UPDATE searchsync_watermark SET watermark = :mark, run_id = :run, updated_at = :now "
                        + "WHERE job_name = :job AND scope = :scope")
                .param("mark", mark).param("run", runId).param("now", now).param("job", job).param("scope", scope).update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO searchsync_watermark (job_name, scope, watermark, run_id, updated_at) "
                            + "VALUES (:job, :scope, :mark, :run, :now)")
                    .param("job", job).param("scope", scope).param("mark", mark).param("run", runId).param("now", now).update();
        }
    }
}
