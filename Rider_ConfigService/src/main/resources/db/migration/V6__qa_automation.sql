-- V6: QA automation runs uploaded by Jenkins and the QA documents (test plan, pilot script).
-- Platform-wide data: deliberately NO tenant_id (like config_coverage_run).
-- Scenarios are stored as a JSON column; the other columns are the index fields.
CREATE TABLE IF NOT EXISTS config_qa_run (
    id                   varchar(36)   PRIMARY KEY,
    environment          varchar(16)   NOT NULL,
    tags                 varchar(500)  NOT NULL,
    status               varchar(16)   NOT NULL,
    total_count          integer       NOT NULL,
    passed_count         integer       NOT NULL,
    failed_count         integer       NOT NULL,
    skipped_count        integer       NOT NULL,
    duration_ms          bigint        NOT NULL,
    started_at           timestamptz   NOT NULL,
    jenkins_job          varchar(200)  NOT NULL,
    jenkins_build_number integer       NOT NULL,
    jenkins_url          varchar(500),
    document_id          varchar(100),
    created_at           timestamptz   NOT NULL,
    scenarios            jsonb         NOT NULL
);

-- Idempotency: one row per Jenkins build and environment (a repeat upload replaces it).
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_run_build ON config_qa_run (environment, jenkins_job, jenkins_build_number);
-- Newest-first list, with and without the environment filter.
CREATE INDEX IF NOT EXISTS ix_config_qa_run_started ON config_qa_run (started_at DESC, id);
CREATE INDEX IF NOT EXISTS ix_config_qa_run_env_started ON config_qa_run (environment, started_at DESC, id);

CREATE TABLE IF NOT EXISTS config_qa_document (
    name        varchar(64)   PRIMARY KEY,
    title       varchar(200)  NOT NULL,
    markdown    text          NOT NULL,
    size_bytes  integer       NOT NULL,
    updated_at  timestamptz   NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_config_qa_document_updated ON config_qa_document (updated_at DESC, name);
