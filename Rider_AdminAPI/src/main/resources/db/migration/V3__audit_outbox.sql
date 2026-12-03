-- Durable outbox of domain audit events awaiting delivery to Rider_AuditService (must-not-lose admin actions).
-- Same document shape as the other admin tables, read/written through shared.persistence.JsonDocumentStore.
-- Rows are deleted once the audit ingest acknowledged them.
CREATE TABLE audit_outbox (
    id         varchar(64) PRIMARY KEY,   -- the audit eventId (re-enqueueing the same event replaces the row)
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_outbox_created_at ON audit_outbox (created_at);
CREATE INDEX idx_audit_outbox_next_attempt ON audit_outbox (((doc->>'nextAttemptAt')::numeric));
CREATE INDEX idx_audit_outbox_created ON audit_outbox (((doc->>'createdAt')::numeric));

-- Single-row lease so only one Admin instance drains the outbox at a time.
CREATE TABLE audit_outbox_lease (
    id         varchar(64) PRIMARY KEY,
    doc        jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
