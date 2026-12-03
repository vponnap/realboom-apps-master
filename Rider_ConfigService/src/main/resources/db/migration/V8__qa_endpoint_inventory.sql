-- V8: API endpoint inventory of the QA dashboard (API workspace). One row per method + path pattern: the endpoints of the
-- gateway privilege catalog (documented) and the ones the API tests called that the catalog does not have (undocumented).
-- Platform-wide data: deliberately NO tenant_id (like config_qa_run). Added as its own migration because V7 may already be
-- applied on a shared database.
CREATE TABLE IF NOT EXISTS config_qa_endpoint (
    id               varchar(36)   PRIMARY KEY,
    method           varchar(8)    NOT NULL,
    path             varchar(300)  NOT NULL,
    privilege_name   varchar(120),
    privilege_id     integer,
    service          varchar(60),
    module           varchar(60)   NOT NULL,
    sub_module       varchar(120)  NOT NULL,
    operation        varchar(10),
    description      varchar(500),
    documented       boolean       NOT NULL,
    hit_count        bigint        NOT NULL,
    call_count       bigint        NOT NULL,
    last_hit_at      timestamptz,
    last_hit_run_id  varchar(36),
    mapped_test_keys jsonb         NOT NULL,
    first_seen_at    timestamptz   NOT NULL,
    synced_at        timestamptz
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_config_qa_endpoint_key ON config_qa_endpoint (method, path);
CREATE INDEX IF NOT EXISTS ix_config_qa_endpoint_module ON config_qa_endpoint (module, sub_module, path);
CREATE INDEX IF NOT EXISTS ix_config_qa_endpoint_sub_module ON config_qa_endpoint (sub_module);
CREATE INDEX IF NOT EXISTS ix_config_qa_endpoint_documented ON config_qa_endpoint (documented, hit_count DESC);
