-- §4.5/§6.4/BR-006 serial units: an individually identified physical unit, serial_number globally
-- unique per item and never reused -- a row is kept for every serial ever seen (terminal SCRAPPED
-- state, never deleted). The primary key on serial_number alone is the DB constraint that enforces
-- BR-006, so no extra unique constraint is added.
create table serial_units (
    serial_number       varchar(50)  not null,
    item_id             varchar(36)  not null,
    lot_id              varchar(100),
    state               varchar(20)  not null,
    current_bucket_key  varchar(300),
    warranty_start      date,
    customer_ref        varchar(255),
    version             int          not null,
    created_by          varchar(100),
    created_at          datetime(6),
    updated_by          varchar(100),
    updated_at          datetime(6),
    primary key (serial_number)
) engine=InnoDB;

create index ix_serial_units_item on serial_units (item_id);
create index ix_serial_units_lot on serial_units (lot_id);
