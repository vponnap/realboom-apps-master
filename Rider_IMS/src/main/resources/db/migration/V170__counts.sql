-- §5.7/§6.6 cycle counting & physical inventory (CNT). One count document per item at one
-- location (item_id is nullable — a whole-location count fans out into one row per item present,
-- per CountDocument's class-level scope note). `created_by`/`created_at`/`updated_by`/`updated_at`
-- back the shared AuditInfo embeddable (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable),
-- reused identically elsewhere.
create table counts (
    id                            varchar(36)   not null,
    legal_entity_id               varchar(36)   not null,
    site_id                       varchar(36)   not null,
    location_id                   varchar(36)   not null,
    item_id                       varchar(36),
    state                         varchar(20)   not null,
    assigned_to                   varchar(100),
    counted_by                    varchar(100),
    counted_quantity              decimal(18,6),
    expected_quantity_at_submit   decimal(18,6),
    variance                      decimal(18,6),
    root_cause_code               varchar(30),
    approved_by                   varchar(100),
    movement_set_id               varchar(36),
    version                       int           not null,
    created_by                    varchar(100),
    created_at                    datetime(6),
    updated_by                    varchar(100),
    updated_at                    datetime(6),
    primary key (id)
) engine=InnoDB;
