-- Baseline schema for the Onboarding microservice (PostgreSQL).
-- Mirrors the JPA entity mappings 1:1 — see each *Entity.java for the authoritative field
-- list. `definition`/`answers` are stored as JSONB and mapped on the Java side via
-- Hibernate 6's @JdbcTypeCode(SqlTypes.JSON) on a raw String field, with the service layer
-- doing the Jackson (de)serialization to/from the typed tree (OnboardingSchemaDefinition)
-- or a generic Map (answers) — see OnboardingSchemaService/OnboardingSubmissionService.

-- ── onboarding_types ─────────────────────────────────────────────────────────
CREATE TABLE onboarding_types (
    id              VARCHAR(64) PRIMARY KEY,
    code            VARCHAR(64) NOT NULL UNIQUE,
    display_name    VARCHAR(255) NOT NULL,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    requires_review BOOLEAN NOT NULL DEFAULT TRUE
);

-- ── onboarding_schemas ───────────────────────────────────────────────────────
CREATE TABLE onboarding_schemas (
    id            VARCHAR(64) PRIMARY KEY,
    type_code     VARCHAR(64) NOT NULL,
    version       INTEGER NOT NULL,
    status        VARCHAR(32) NOT NULL,
    definition    JSONB NOT NULL,
    published_at  TIMESTAMP,
    created_at    TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT uq_onboarding_schemas_type_version UNIQUE (type_code, version)
);
CREATE INDEX idx_onboarding_schemas_type_status ON onboarding_schemas(type_code, status);

-- ── onboarding_submissions ───────────────────────────────────────────────────
CREATE TABLE onboarding_submissions (
    id                   VARCHAR(64) PRIMARY KEY,
    type_code            VARCHAR(64) NOT NULL,
    schema_version       INTEGER NOT NULL,
    subject_id           VARCHAR(255),
    status               VARCHAR(32) NOT NULL,
    answers              JSONB NOT NULL,
    workflow_instance_id VARCHAR(255),
    rejection_reason     VARCHAR(2000),
    created_at           TIMESTAMP NOT NULL DEFAULT now(),
    updated_at           TIMESTAMP NOT NULL DEFAULT now()
);
CREATE INDEX idx_onboarding_submissions_type_status ON onboarding_submissions(type_code, status);
CREATE INDEX idx_onboarding_submissions_workflow_instance ON onboarding_submissions(workflow_instance_id);
