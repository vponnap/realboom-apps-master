-- §2.3/§4.4 the stock ledger: MovementSet (idempotency/grouping header), Movement (immutable ledger
-- row, BR-001), StockBucketBalance (on-hand projection, materialised by atomic upsert).

create table movement_sets (
    id                  varchar(36)  not null,
    idempotency_key     varchar(100) not null,
    posted_at           datetime(6)  not null,
    actor_id            varchar(100) not null,
    reversal_of_set_id  varchar(36),
    primary key (id)
) engine=InnoDB;

alter table movement_sets add constraint uq_movement_sets_idempotency_key unique (idempotency_key);

create table movements (
    id                      varchar(26)  not null,
    movement_set_id         varchar(36)  not null,
    posted_at               datetime(6)  not null,
    effective_date          date         not null,

    source_system_bucket    varchar(20),
    source_legal_entity_id  varchar(36),
    source_site_id          varchar(36),
    source_location_id      varchar(36),
    source_item_id          varchar(36),
    source_lot              varchar(30),
    source_serial           varchar(50),
    source_ownership        varchar(20),
    source_status           varchar(20),
    source_bucket_key       varchar(300),

    dest_system_bucket      varchar(20),
    dest_legal_entity_id    varchar(36),
    dest_site_id            varchar(36),
    dest_location_id        varchar(36),
    dest_item_id            varchar(36),
    dest_lot                varchar(30),
    dest_serial             varchar(50),
    dest_ownership          varchar(20),
    dest_status             varchar(20),
    dest_bucket_key         varchar(300),

    quantity                decimal(18,6) not null,
    reason_code             varchar(30)   not null,
    document_ref            varchar(60),
    unit_cost               decimal(18,4),
    currency                varchar(3),
    actor_id                varchar(100)  not null,
    device_id               varchar(100),
    reversal_of             varchar(26),
    primary key (id)
) engine=InnoDB;

alter table movements add constraint fk_movements_set foreign key (movement_set_id) references movement_sets (id);
alter table movements add constraint fk_movements_reason_code foreign key (reason_code) references reason_codes (code);

create index ix_movements_set on movements (movement_set_id);
create index ix_movements_source_bucket on movements (source_bucket_key);
create index ix_movements_dest_bucket on movements (dest_bucket_key);
create index ix_movements_source_item on movements (source_item_id);
create index ix_movements_dest_item on movements (dest_item_id);

create table stock_bucket_balances (
    bucket_key       varchar(300)  not null,
    legal_entity_id  varchar(36),
    site_id          varchar(36),
    location_id      varchar(36),
    item_id          varchar(36),
    lot              varchar(30),
    serial           varchar(50),
    ownership        varchar(20),
    status           varchar(20),
    quantity         decimal(18,6) not null,
    updated_at       datetime(6)   not null,
    primary key (bucket_key)
) engine=InnoDB;

create index ix_balances_item on stock_bucket_balances (item_id);
create index ix_balances_location on stock_bucket_balances (location_id);
