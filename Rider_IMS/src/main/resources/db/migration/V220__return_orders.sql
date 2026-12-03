-- §5.9 Returns & RMA (RTN). ReturnOrder: RMA request -> authorise -> receive to returns bay ->
-- inspect & grade -> disposition -> credit/replace. `created_by`/`created_at`/`updated_by`/
-- `updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused identically elsewhere.
create table return_orders (
    id                             varchar(36)     not null,
    original_movement_set_id       varchar(36),
    legal_entity_id                varchar(36)     not null,
    site_id                        varchar(36)     not null,
    item_id                        varchar(36)     not null,
    quantity                       decimal(18,6)   not null,
    lot                            varchar(30),
    serial                         varchar(50),
    customer_ref                   varchar(255),
    reason_code                    varchar(30),
    state                          varchar(20)     not null,
    authorised_by                  varchar(100),
    received_quantity              decimal(18,6),
    holding_location_id            varchar(36),
    grade                          varchar(20),
    graded_by                      varchar(100),
    disposition                    varchar(20),
    dispositioned_by               varchar(100),
    disposition_reason             varchar(500),
    disposition_movement_set_id    varchar(36),
    credit_triggered               bit             not null,
    version                        int             not null,
    created_by                     varchar(100),
    created_at                     datetime(6),
    updated_by                     varchar(100),
    updated_at                     datetime(6),
    primary key (id)
) engine=InnoDB;
