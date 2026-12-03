-- Changes to a workflow definition waiting for a second person to approve them (workflow.definitions.require-approval).
-- Everything else this service stores is in Flowable's own ACT_* tables. Idempotent: it runs on every start.
CREATE TABLE IF NOT EXISTS workflow_definition_proposals (
    id              VARCHAR(64)  PRIMARY KEY,
    process_key     VARCHAR(255) NOT NULL,
    process_name    VARCHAR(255),
    xml             TEXT         NOT NULL,
    note            VARCHAR(250),
    proposed_by     VARCHAR(255) NOT NULL,
    proposed_at     TIMESTAMP    NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    decided_by      VARCHAR(255),
    decided_at      TIMESTAMP,
    decision_note   VARCHAR(500),
    deployed_version INTEGER
);
-- A named lease, so a job that must run on one instance at a time (the overdue check) does, when the service runs on several.
CREATE TABLE IF NOT EXISTS workflow_locks (
    name         VARCHAR(100) PRIMARY KEY,
    locked_until TIMESTAMP    NOT NULL,
    locked_by    VARCHAR(255)
);
-- Who each step was last handed to by automatic allocation, so round-robin carries on from the right person
-- after a restart and across several instances. The row is locked while a task is being allocated.
CREATE TABLE IF NOT EXISTS workflow_allocation_cursor (
    cursor_key   VARCHAR(255) PRIMARY KEY,
    last_user_id VARCHAR(255),
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_workflow_proposals_status ON workflow_definition_proposals(status, process_key);
-- Maker-checker "change requests": a maker proposes a change to a record owned by another service (before/after snapshots),
-- a checker approves or rejects it, and only after approval is the owner told to apply it (see docs/CHANGE_REQUESTS.md).
CREATE TABLE IF NOT EXISTS workflow_change_requests (
    id                  VARCHAR(64)  PRIMARY KEY,
    subject_type        VARCHAR(60)  NOT NULL,
    subject_id          VARCHAR(120) NOT NULL,
    title               VARCHAR(200) NOT NULL,
    summary             TEXT,
    before_json         TEXT         NOT NULL,
    after_json          TEXT         NOT NULL,
    before_hash         VARCHAR(64)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    maker               VARCHAR(64)  NOT NULL,
    maker_comment       TEXT,
    checker             VARCHAR(64),
    checker_comment     TEXT,
    instance_id         VARCHAR(64),
    flow_key            VARCHAR(100) NOT NULL,
    callback_url        VARCHAR(500) NOT NULL,
    previous_request_id VARCHAR(64),
    created_at          TIMESTAMP    NOT NULL,
    decided_at          TIMESTAMP,
    applied_at          TIMESTAMP,
    apply_attempts      INTEGER      NOT NULL DEFAULT 0,
    next_apply_at       TIMESTAMP,
    apply_error         VARCHAR(500)
);
CREATE INDEX IF NOT EXISTS idx_wf_change_requests_status ON workflow_change_requests(status);
CREATE INDEX IF NOT EXISTS idx_wf_change_requests_subject ON workflow_change_requests(subject_type, subject_id);
CREATE INDEX IF NOT EXISTS idx_wf_change_requests_maker ON workflow_change_requests(maker);
-- What happened to a change request after the review ended (apply attempts and their result), shown on its timeline.
-- The review instance is finished by then, and the engine accepts no more history on a finished instance.
CREATE TABLE IF NOT EXISTS workflow_change_request_events (
    id         VARCHAR(64)  PRIMARY KEY,
    request_id VARCHAR(64)  NOT NULL,
    event_at   TIMESTAMP    NOT NULL,
    type       VARCHAR(40)  NOT NULL,
    actor      VARCHAR(64),
    detail     VARCHAR(600)
);
CREATE INDEX IF NOT EXISTS idx_wf_change_request_events_request ON workflow_change_request_events(request_id, event_at);
-- Outbox of end-of-flow callbacks to the owning service (Onboarding, AdminAPI, ...). A row is written in the same
-- transaction that completes the process instance, so a decision can never be lost; it is delivered after commit and,
-- if the owner is down, retried by a job with doubling waits. PENDING -> DELIVERED, or FAILED once attempts run out.
CREATE TABLE IF NOT EXISTS workflow_callbacks (
    id              VARCHAR(64)   PRIMARY KEY,
    instance_id     VARCHAR(64)   NOT NULL,
    idempotency_key VARCHAR(255)  NOT NULL,
    callback_url    VARCHAR(1000) NOT NULL,
    payload_json    TEXT          NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    attempts        INTEGER       NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP,
    last_error      VARCHAR(500),
    created_at      TIMESTAMP     NOT NULL,
    delivered_at    TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_wf_callbacks_due ON workflow_callbacks(status, next_attempt_at);
CREATE INDEX IF NOT EXISTS idx_wf_callbacks_instance ON workflow_callbacks(instance_id);
-- Organization (tenant) separation: the organization a change request / callback belongs to (the maker's session, or the
-- request the callback reports on). Null = no organization (rows from before this column, or made without one); those stay
-- visible to everyone. Requests in the engine carry theirs as the organizationId process variable.
ALTER TABLE workflow_change_requests ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE workflow_callbacks ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
CREATE INDEX IF NOT EXISTS idx_wf_change_requests_tenant ON workflow_change_requests(tenant_id);
CREATE INDEX IF NOT EXISTS idx_wf_callbacks_tenant ON workflow_callbacks(tenant_id, status);
