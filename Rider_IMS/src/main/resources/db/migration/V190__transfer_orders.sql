-- §5.6 TRF: inter-site transfer orders. `created_by`/`created_at`/`updated_by`/`updated_at` back
-- the shared AuditInfo embeddable (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable).
create table transfer_orders (
    id                         varchar(36)   not null,

    source_entity_id           varchar(36),
    source_site_id             varchar(36)   not null,
    source_location_id         varchar(36)   not null,

    dest_entity_id             varchar(36),
    dest_site_id               varchar(36)   not null,
    dest_location_id           varchar(36),

    item_id                    varchar(36)   not null,
    quantity                   decimal(18,6) not null,
    lot                        varchar(30),
    serial                     varchar(50),

    state                      varchar(20)   not null,
    price_method               varchar(20)   not null,
    transfer_price             decimal(18,4),
    currency                   varchar(3),
    fx_rate                    decimal(18,6),

    despatched_at              datetime(6),
    received_at                datetime(6),
    despatch_movement_set_id   varchar(36),
    receipt_movement_set_id    varchar(36),

    actual_received_quantity   decimal(18,6),
    discrepancy_noted          bit           not null,

    version                    int           not null,
    created_by                 varchar(100),
    created_at                 datetime(6),
    updated_by                 varchar(100),
    updated_at                 datetime(6),
    primary key (id)
) engine=InnoDB;
