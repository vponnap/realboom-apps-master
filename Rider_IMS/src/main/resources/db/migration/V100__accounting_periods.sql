-- §7.5 BR-050/BR-005 accounting periods: OPEN/SOFT_CLOSED/HARD_CLOSED lifecycle gating postings
-- into the ledger by (legal entity, effective date). `created_by`/`created_at`/`updated_by`/
-- `updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), same as legal_entities.
create table accounting_periods (
    id               varchar(36)  not null,
    legal_entity_id  varchar(36)  not null,
    period_start     date         not null,
    period_end       date         not null,
    status           varchar(20)  not null,
    version          int          not null,
    created_by       varchar(100),
    created_at       datetime(6),
    updated_by       varchar(100),
    updated_at       datetime(6),
    primary key (id)
) engine=InnoDB;

create index ix_accounting_periods_entity on accounting_periods (legal_entity_id);
