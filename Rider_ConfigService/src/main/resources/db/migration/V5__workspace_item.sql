-- V5: the operations workspace: notes, to-dos, tasks, record notes and handover notes.
-- Organization data: tenant_id is NOT NULL and every query filters on it. Private kinds (NOTE, TODO) are filtered by owner on top.
CREATE TABLE IF NOT EXISTS config_workspace_item (
    id            varchar(36)   PRIMARY KEY,
    tenant_id     varchar(64)   NOT NULL,
    kind          varchar(16)   NOT NULL,
    title         varchar(200),
    body          varchar(4000),
    owner_id      varchar(64)   NOT NULL,
    assignee_id   varchar(64),
    visibility    varchar(16)   NOT NULL,
    status        varchar(8)    NOT NULL,
    priority      varchar(8)    NOT NULL,
    due_at        timestamptz,
    remind_at     timestamptz,
    ref_type      varchar(40),
    ref_id        varchar(100),
    created_at    timestamptz   NOT NULL,
    updated_at    timestamptz   NOT NULL,
    completed_at  timestamptz
);

-- The newest-first list of an organization, narrowed by kind and status.
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_kind ON config_workspace_item (tenant_id, kind, status, created_at DESC, id);
-- "Mine" and "assigned to me".
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_owner ON config_workspace_item (tenant_id, owner_id);
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_assignee ON config_workspace_item (tenant_id, assignee_id) WHERE assignee_id IS NOT NULL;
-- The notes of one record.
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_ref ON config_workspace_item (tenant_id, ref_type, ref_id) WHERE ref_type IS NOT NULL;
-- Overdue and reminder sweeps of the Today counters.
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_due ON config_workspace_item (tenant_id, due_at) WHERE due_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_workspace_tenant_remind ON config_workspace_item (tenant_id, remind_at) WHERE remind_at IS NOT NULL;
