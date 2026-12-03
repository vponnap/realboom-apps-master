-- V7: QA dashboard. Runs get a release, suite and workspace; test cases and test sets get their own tables.
-- Platform-wide data: deliberately NO tenant_id (like config_qa_run and config_coverage_run).

-- ---- runs: release, suite, workspace (old rows keep working as the API workspace) ----
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS release_name varchar(64)  NOT NULL DEFAULT 'LEGACY';
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS suite        varchar(16)  NOT NULL DEFAULT 'OTHER';
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS workspace    varchar(8)   NOT NULL DEFAULT 'API';
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS test_set_id  varchar(36);
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS triggered_by varchar(100);
ALTER TABLE config_qa_run ADD COLUMN IF NOT EXISTS report_url   varchar(500);

-- One Jenkins build publishes two runs (UI and API): the idempotency key now includes the workspace.
DROP INDEX IF EXISTS ux_config_qa_run_build;
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_run_build_ws
    ON config_qa_run (environment, jenkins_job, jenkins_build_number, workspace);
CREATE INDEX IF NOT EXISTS ix_config_qa_run_ws_started ON config_qa_run (workspace, started_at DESC, id);
CREATE INDEX IF NOT EXISTS ix_config_qa_run_release ON config_qa_run (release_name, workspace);
CREATE INDEX IF NOT EXISTS ix_config_qa_run_test_set ON config_qa_run (test_set_id, started_at DESC);

-- ---- test case aggregate: one row per workspace + environment + test key ----
CREATE TABLE IF NOT EXISTS config_qa_test_case (
    id                   varchar(36)   PRIMARY KEY,
    workspace            varchar(8)    NOT NULL,
    environment          varchar(16)   NOT NULL,
    tc_id                varchar(40),
    test_key             varchar(300)  NOT NULL,
    name                 varchar(500)  NOT NULL,
    app                  varchar(40),
    module               varchar(40)   NOT NULL,
    sub_module           varchar(120)  NOT NULL,
    suites               varchar(80)   NOT NULL,
    latest_status        varchar(16)   NOT NULL,
    run_count            integer       NOT NULL,
    pass_count           integer       NOT NULL,
    fail_count           integer       NOT NULL,
    skip_count           integer       NOT NULL,
    last_duration_ms     bigint        NOT NULL,
    last_run_at          timestamptz   NOT NULL,
    last_run_id          varchar(36)   NOT NULL,
    last_release         varchar(64)   NOT NULL,
    last_report_url      varchar(500),
    last_failure_message varchar(2000),
    failure_category     varchar(24),
    first_seen_at        timestamptz   NOT NULL,
    history              jsonb         NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_test_case_key ON config_qa_test_case (workspace, environment, test_key);
CREATE INDEX IF NOT EXISTS ix_config_qa_test_case_module ON config_qa_test_case (workspace, module, sub_module);
CREATE INDEX IF NOT EXISTS ix_config_qa_test_case_status ON config_qa_test_case (workspace, latest_status);
CREATE INDEX IF NOT EXISTS ix_config_qa_test_case_last_run ON config_qa_test_case (workspace, last_run_at DESC, id);
CREATE INDEX IF NOT EXISTS ix_config_qa_test_case_release ON config_qa_test_case (workspace, last_release);

-- ---- test sets ----
CREATE TABLE IF NOT EXISTS config_qa_test_set (
    id             varchar(36)   PRIMARY KEY,
    name           varchar(100)  NOT NULL,
    workspace      varchar(8)    NOT NULL,
    suite          varchar(16)   NOT NULL,
    tag_expression varchar(300)  NOT NULL,
    description    varchar(500)  NOT NULL,
    created_by     varchar(100)  NOT NULL,
    created_at     timestamptz   NOT NULL,
    updated_at     timestamptz   NOT NULL,
    version        bigint        NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_test_set_name ON config_qa_test_set (name);
CREATE INDEX IF NOT EXISTS ix_config_qa_test_set_workspace ON config_qa_test_set (workspace, name);
