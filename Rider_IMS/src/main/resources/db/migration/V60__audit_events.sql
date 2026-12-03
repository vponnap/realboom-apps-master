-- §4.1/FR-SEC-005/006: append-only audit trail. No update/delete is ever issued against this table
-- by application code (AuditEventRepository has no such method) -- enforced by convention here,
-- not yet by a DB-level trigger/grant restriction (that hardening is SEC-module follow-up work).
create table audit_events (
    id             varchar(36)  not null,
    occurred_at    datetime(6)  not null,
    actor_id       varchar(100) not null,
    subject_type   varchar(60)  not null,
    subject_id     varchar(36)  not null,
    action         varchar(60)  not null,
    before_value   varchar(2000),
    after_value    varchar(2000),
    reason         varchar(500),
    correlation_id varchar(36),
    primary key (id)
) engine=InnoDB;

create index ix_audit_events_subject on audit_events (subject_type, subject_id);
