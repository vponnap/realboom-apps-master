-- V4: code-coverage runs uploaded from scripts/collect-coverage.mjs.
-- Platform-wide data: deliberately NO tenant_id. The newest 90 runs are kept (railcab.config.coverage.retained-runs).
-- The collector document is stored as received after validation (jsonb); the other columns are the index fields.
CREATE TABLE IF NOT EXISTS config_coverage_run (
    run_id            varchar(36)  PRIMARY KEY,
    created_at        timestamptz  NOT NULL,
    uploaded_by       varchar(64)  NOT NULL,
    git_branch        varchar(200),
    git_commit        varchar(200),
    project_count     integer      NOT NULL,
    ok_count          integer      NOT NULL,
    missing_count     integer      NOT NULL,
    below_floor_count integer      NOT NULL,
    at_target_count   integer      NOT NULL,
    document          jsonb        NOT NULL
);

-- Serves the newest-first list and the retention pass (created_at desc, run_id).
CREATE INDEX IF NOT EXISTS ix_config_coverage_run_created ON config_coverage_run (created_at DESC, run_id);
