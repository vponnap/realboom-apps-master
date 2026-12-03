-- V9: Test Case Studio (API workspace): single-request API test cases written in the portal and run by Jenkins.
-- Platform-wide data: deliberately NO tenant_id (like config_qa_run).
CREATE TABLE IF NOT EXISTS config_qa_studio_case (
    id          varchar(36)   PRIMARY KEY,
    tc_number   integer       NOT NULL,
    name        varchar(150)  NOT NULL,
    description varchar(500)  NOT NULL,
    module      varchar(40)   NOT NULL,
    sub_module  varchar(100)  NOT NULL,
    suite       varchar(16)   NOT NULL,
    enabled     boolean       NOT NULL,
    auth        varchar(16)   NOT NULL,
    method      varchar(8)    NOT NULL,
    path        varchar(300)  NOT NULL,
    query       jsonb         NOT NULL,
    headers     jsonb         NOT NULL,
    body        text,
    assertions  jsonb         NOT NULL,
    version     bigint        NOT NULL,
    created_by  varchar(100)  NOT NULL,
    created_at  timestamptz   NOT NULL,
    updated_by  varchar(100)  NOT NULL,
    updated_at  timestamptz   NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_studio_case_number ON config_qa_studio_case (tc_number);
CREATE INDEX IF NOT EXISTS ix_config_qa_studio_case_module ON config_qa_studio_case (module, sub_module);
CREATE INDEX IF NOT EXISTS ix_config_qa_studio_case_enabled ON config_qa_studio_case (enabled, tc_number);

-- The high-water mark of the case numbers: only goes up, so a number is never given out twice, even after a delete.
CREATE TABLE IF NOT EXISTS config_qa_studio_counter (
    id          varchar(16)   PRIMARY KEY,
    last_number integer       NOT NULL
);
INSERT INTO config_qa_studio_counter (id, last_number) VALUES ('studio', 0) ON CONFLICT (id) DO NOTHING;
