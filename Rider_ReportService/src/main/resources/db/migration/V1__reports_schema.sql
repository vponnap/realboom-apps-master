-- Rider_ReportService relational schema (PostgreSQL). Never edit once applied: add V2__... instead.
-- Every organization-owned table carries owner_tenant_id (the @TenantId discriminator, always the leading index column).
-- Nested and variable structures are jsonb. Unique keys mirror the MongoDB unique indexes of the original service.

CREATE TABLE system_configuration (
    id                       VARCHAR(255) PRIMARY KEY,
    owner_tenant_id          VARCHAR(64),
    product_name             VARCHAR(100) NOT NULL,
    is_deleted               BOOLEAN,
    active                   BOOLEAN,
    merchant_config_endpoint VARCHAR(255),
    payload                  JSONB
);
-- A product name is unique within an organization among non-deleted configurations (Mongo: partial unique index).
CREATE UNIQUE INDEX uk_system_configuration_tenant_product ON system_configuration (owner_tenant_id, product_name)
    WHERE is_deleted IS NOT TRUE;
CREATE INDEX idx_system_configuration_tenant_endpoint ON system_configuration (owner_tenant_id, merchant_config_endpoint);

CREATE TABLE system_config_history (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    product_name    VARCHAR(255),
    version         INTEGER,
    snapshot_json   TEXT,
    changed_at      TIMESTAMP(6) WITH TIME ZONE,
    change_reason   VARCHAR(255)
);
CREATE INDEX idx_system_config_history_tenant_product_version ON system_config_history (owner_tenant_id, product_name, version);

CREATE TABLE temp_storage (
    id                            VARCHAR(255) PRIMARY KEY,
    owner_tenant_id               VARCHAR(64),
    kv_obj                        JSONB,
    data_time_stamp_of_creation   TIMESTAMP(6)
);
CREATE INDEX idx_temp_storage_tenant ON temp_storage (owner_tenant_id);

CREATE TABLE reports_configuration (
    id                    VARCHAR(255) PRIMARY KEY,
    owner_tenant_id       VARCHAR(64),
    product_name          VARCHAR(100) NOT NULL,
    report_specifications JSONB,
    created_by            VARCHAR(255),
    created_at            TIMESTAMP(6) WITH TIME ZONE,
    updated_by            VARCHAR(255),
    updated_at            TIMESTAMP(6) WITH TIME ZONE,
    version               INTEGER,
    active                BOOLEAN,
    deprecated            BOOLEAN,
    is_deleted            BOOLEAN,
    deleted_at            TIMESTAMP(6) WITH TIME ZONE,
    deleted_by            VARCHAR(255)
);
CREATE INDEX idx_reports_configuration_tenant_product ON reports_configuration (owner_tenant_id, product_name);
CREATE INDEX idx_reports_configuration_tenant_deleted ON reports_configuration (owner_tenant_id, is_deleted);

CREATE TABLE report_spec_history (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    report_code     VARCHAR(255),
    product_name    VARCHAR(255),
    version         INTEGER,
    snapshot_json   TEXT,
    changed_by      VARCHAR(255),
    changed_at      TIMESTAMP(6) WITH TIME ZONE,
    change_reason   VARCHAR(255)
);
CREATE INDEX idx_report_spec_history_tenant_code_version ON report_spec_history (owner_tenant_id, report_code, product_name, version);

CREATE TABLE template_config (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    product_name    VARCHAR(100),
    template_name   VARCHAR(200),
    report_format   VARCHAR(255),
    template_code   VARCHAR(100),
    is_deleted      BOOLEAN,
    active          BOOLEAN,
    payload         JSONB
);
CREATE INDEX idx_template_config_tenant_product_format ON template_config (owner_tenant_id, product_name, report_format);
CREATE INDEX idx_template_config_tenant_code ON template_config (owner_tenant_id, template_code);
CREATE INDEX idx_template_config_tenant_deleted ON template_config (owner_tenant_id, is_deleted);

CREATE TABLE template_config_history (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    template_id     VARCHAR(255),
    template_name   VARCHAR(255),
    version         INTEGER,
    snapshot_json   TEXT,
    changed_by      VARCHAR(255),
    changed_at      TIMESTAMP(6) WITH TIME ZONE,
    change_reason   VARCHAR(255)
);
CREATE INDEX idx_template_config_history_tenant_template_version ON template_config_history (owner_tenant_id, template_id, version);

CREATE TABLE custom_field_config (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    product_name    VARCHAR(100) NOT NULL,
    is_deleted      BOOLEAN,
    is_latest       BOOLEAN,
    payload         JSONB
);
CREATE INDEX idx_custom_field_config_tenant_product ON custom_field_config (owner_tenant_id, product_name, is_latest, is_deleted);

CREATE TABLE custom_field_config_history (
    id               VARCHAR(255) PRIMARY KEY,
    owner_tenant_id  VARCHAR(64),
    parent_config_id VARCHAR(255),
    product_name     VARCHAR(255),
    version          INTEGER,
    created_at       TIMESTAMP(6) WITH TIME ZONE,
    archived_at      TIMESTAMP(6) WITH TIME ZONE,
    archived_by      VARCHAR(255),
    snapshot_json    TEXT
);
CREATE INDEX idx_custom_field_config_history_tenant_parent ON custom_field_config_history (owner_tenant_id, parent_config_id, version);

CREATE TABLE merchant_directory (
    id                      VARCHAR(255) PRIMARY KEY,
    owner_tenant_id         VARCHAR(64),
    product_name            VARCHAR(255),
    merchant_id             VARCHAR(255),
    mid                     VARCHAR(255),
    merchant_name           VARCHAR(255),
    sub_merchant_id         VARCHAR(255),
    merchant_vpa            VARCHAR(255),
    mcc_code                VARCHAR(255),
    merchant_status         VARCHAR(255),
    orchestration_enabled   BOOLEAN,
    tenant_id               VARCHAR(255),
    email                   VARCHAR(255),
    mobile_number           VARCHAR(255),
    organization_id         VARCHAR(255),
    status                  VARCHAR(255),
    active                  BOOLEAN,
    created_by              VARCHAR(255),
    created_at              TIMESTAMP(6) WITH TIME ZONE,
    is_deleted              BOOLEAN,
    version                 INTEGER,
    is_latest               BOOLEAN,
    deleted_at              TIMESTAMP(6) WITH TIME ZONE,
    deleted_by              VARCHAR(255),
    deprecated              BOOLEAN,
    last_update_semantic    BOOLEAN,
    change_reason           TEXT,
    validated               BOOLEAN,
    updated_by              VARCHAR(255),
    updated_at              TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uk_merchant_directory_tenant_product_mid UNIQUE (owner_tenant_id, product_name, mid)
);
CREATE INDEX idx_merchant_directory_tenant_product_mid ON merchant_directory (owner_tenant_id, product_name, mid);
CREATE INDEX idx_merchant_directory_tenant_merchant ON merchant_directory (owner_tenant_id, merchant_id);

CREATE TABLE reports_metadata (
    id                 VARCHAR(255) PRIMARY KEY,
    owner_tenant_id    VARCHAR(64),
    processing_status  VARCHAR(255),
    queued_at          TIMESTAMP(6) WITH TIME ZONE,
    execution_start_time TIMESTAMP(6) WITH TIME ZONE,
    product_name       VARCHAR(255),
    report_code        VARCHAR(255),
    report_format      VARCHAR(255),
    retryable          BOOLEAN,
    retry_status       VARCHAR(255),
    attempt_count      INTEGER,
    max_retries        INTEGER,
    payload            JSONB,
    version            BIGINT
);
CREATE INDEX idx_reports_metadata_queue ON reports_metadata (owner_tenant_id, processing_status, queued_at, id);
CREATE INDEX idx_reports_metadata_active_report ON reports_metadata (owner_tenant_id, processing_status, product_name, report_code);
CREATE INDEX idx_reports_metadata_stale_progress ON reports_metadata (owner_tenant_id, processing_status, execution_start_time);
CREATE INDEX idx_reports_metadata_retry ON reports_metadata (owner_tenant_id, retryable, retry_status);

CREATE TABLE file_upload_metadata (
    id                 VARCHAR(255) PRIMARY KEY,
    owner_tenant_id    VARCHAR(64),
    product_name       VARCHAR(255),
    file_name          VARCHAR(255),
    title              VARCHAR(255),
    version_id         VARCHAR(255),
    file_path          VARCHAR(255),
    file_status        VARCHAR(255),
    file_uploaded_date VARCHAR(255),
    file_uploaded_time VARCHAR(255)
);
CREATE INDEX idx_file_upload_metadata_tenant_product_file ON file_upload_metadata (owner_tenant_id, product_name, file_name);

CREATE TABLE notification (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    user_id         VARCHAR(255),
    title           VARCHAR(255),
    message         TEXT,
    module          VARCHAR(255),
    type            VARCHAR(255),
    read            BOOLEAN NOT NULL,
    created_at      TIMESTAMP(6) WITH TIME ZONE
);
CREATE INDEX idx_notification_tenant_user_created ON notification (owner_tenant_id, user_id, created_at DESC);
-- Mongo expires notifications after 30 days (TTL index); the retention job deletes by this index.
CREATE INDEX idx_notification_created ON notification (created_at);

CREATE TABLE audit_log_entry (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    payload         JSONB
);
CREATE INDEX idx_audit_log_entry_tenant ON audit_log_entry (owner_tenant_id);
CREATE INDEX idx_audit_log_entry_tenant_time ON audit_log_entry (owner_tenant_id, ((payload ->> 'timestamp')));

CREATE TABLE merchant_report_batch (
    id                               VARCHAR(255) PRIMARY KEY,
    owner_tenant_id                  VARCHAR(64),
    product_name                     VARCHAR(255),
    report_name                      VARCHAR(255),
    report_code                      VARCHAR(255),
    username                         VARCHAR(255),
    selection_type                   VARCHAR(255),
    request                          JSONB,
    report_spec                      JSONB,
    status                           VARCHAR(255),
    created_at                       TIMESTAMP(6) WITH TIME ZONE,
    build_started_at                 TIMESTAMP(6) WITH TIME ZONE,
    build_completed_at               TIMESTAMP(6) WITH TIME ZONE,
    expires_at                       TIMESTAMP(6) WITH TIME ZONE,
    build_cursor                     INTEGER NOT NULL,
    build_cursor_merchant_id         VARCHAR(255),
    using_embedded_merchant_fallback BOOLEAN,
    total_merchants                  INTEGER NOT NULL,
    queued_merchants                 INTEGER NOT NULL,
    failure_reason                   TEXT
);
CREATE INDEX idx_merchant_report_batch_status_created ON merchant_report_batch (owner_tenant_id, status, created_at, id);
CREATE INDEX idx_merchant_report_batch_product_report ON merchant_report_batch (owner_tenant_id, product_name, report_code, status);
CREATE INDEX idx_merchant_report_batch_expires ON merchant_report_batch (expires_at);

CREATE TABLE merchant_report_job (
    id                           VARCHAR(255) PRIMARY KEY,
    owner_tenant_id              VARCHAR(64),
    batch_id                     VARCHAR(255),
    product_name                 VARCHAR(255),
    report_name                  VARCHAR(255),
    report_code                  VARCHAR(255),
    merchant_id                  VARCHAR(255),
    status                       VARCHAR(255),
    queued_at                    TIMESTAMP(6) WITH TIME ZONE,
    started_at                   TIMESTAMP(6) WITH TIME ZONE,
    completed_at                 TIMESTAMP(6) WITH TIME ZONE,
    total_execution_duration_ms  BIGINT,
    expires_at                   TIMESTAMP(6) WITH TIME ZONE,
    attempt_count                INTEGER,
    failure_reason               VARCHAR(255)
);
CREATE INDEX idx_merchant_report_job_claim ON merchant_report_job (owner_tenant_id, status, queued_at, id);
CREATE INDEX idx_merchant_report_job_batch ON merchant_report_job (owner_tenant_id, batch_id, status);
CREATE INDEX idx_merchant_report_job_product_report ON merchant_report_job (owner_tenant_id, product_name, report_code, status);
CREATE INDEX idx_merchant_report_job_merchant ON merchant_report_job (owner_tenant_id, product_name, merchant_id, status);
CREATE INDEX idx_merchant_report_job_expires ON merchant_report_job (expires_at);

-- Distributed lock (replaces the Mongo C017 collection). lock_key already contains the organization.
CREATE TABLE report_lock (
    lock_key   VARCHAR(255) PRIMARY KEY,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_report_lock_expires ON report_lock (expires_at);

CREATE TABLE global_search_index (
    id              VARCHAR(255) PRIMARY KEY,
    owner_tenant_id VARCHAR(64),
    title           VARCHAR(500),
    subtitle        VARCHAR(500),
    search_text     TEXT,
    tenant_id       VARCHAR(255),
    module_name     VARCHAR(255),
    ref_collection  VARCHAR(255),
    ref_id          VARCHAR(255),
    highlights      JSONB,
    created_at      TIMESTAMP(6) WITH TIME ZONE,
    updated_at      TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uk_global_search_index_tenant_ref UNIQUE (owner_tenant_id, ref_collection, ref_id)
);
CREATE INDEX idx_global_search_index_ref ON global_search_index (ref_collection, ref_id);

CREATE TABLE search_config (
    id                VARCHAR(255) PRIMARY KEY,
    owner_tenant_id   VARCHAR(64),
    collection_name   VARCHAR(255),
    module_name       VARCHAR(255),
    searchable_fields JSONB,
    display_fields    JSONB,
    enabled           BOOLEAN,
    priority          INTEGER
);
CREATE INDEX idx_search_config_tenant ON search_config (owner_tenant_id, collection_name);
