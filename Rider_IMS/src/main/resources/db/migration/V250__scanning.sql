-- §5.11 FR-SCN-008/FR-SCN-003/004 scanning module: registered handheld/RFID devices, and a
-- journal of scan events keyed by the client-generated event id for idempotent offline replay.

create table devices (
    id                    varchar(100) not null,
    device_type           varchar(20)  not null,
    assigned_to_user_id   varchar(100),
    firmware_version      varchar(40),
    battery_percent       int,
    last_seen_at          datetime(6),
    active                bit          not null,
    deactivation_reason   varchar(500),
    version               int          not null,
    primary key (id)
) engine=InnoDB;

create table scan_events (
    id                    varchar(100) not null,
    device_id             varchar(100),
    raw_data              varchar(500),
    client_captured_at    datetime(6),
    received_at           datetime(6)  not null,
    primary key (id)
) engine=InnoDB;
