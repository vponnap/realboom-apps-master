-- §5.13/§9.5 Integrations (INT): durable outbox for at-least-once domain-event delivery
-- (FR-INT-002), an inbound EDI/flat-file intake journal (FR-INT-004/005), and dead-lettered
-- messages visible/replayable by an administrator (FR-INT-007).

create table outbox_events (
    id             varchar(36)  not null,
    event_type     varchar(100) not null,
    aggregate_key  varchar(100),
    payload_json   TEXT,
    occurred_at    datetime(6)  not null,
    primary key (id)
) engine=InnoDB;

create index ix_outbox_events_occurred_at on outbox_events (occurred_at);

create table inbound_integration_messages (
    id                            varchar(36)  not null,
    channel                       varchar(20)  not null,
    transaction_set_or_file_name  varchar(100) not null,
    partner_id                    varchar(100),
    raw_payload                   TEXT,
    status                        varchar(20)  not null,
    error_reason                  varchar(500),
    received_at                   datetime(6)  not null,
    processed_at                  datetime(6),
    primary key (id)
) engine=InnoDB;

create table dead_letter_messages (
    id                varchar(36)  not null,
    source_interface  varchar(100) not null,
    payload           TEXT,
    error_reason      varchar(500),
    received_at       datetime(6)  not null,
    retry_count       int          not null,
    resolved          bit          not null,
    primary key (id)
) engine=InnoDB;
