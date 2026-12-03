-- §4.2 items. description/base_uom/tracking_mode/category_id are nullable: an item can sit in
-- DRAFT with these unset (§5.1 process: "Request -> Draft & enrich -> Quality gate -> Approve"),
-- and FR-ITM-006's field-completeness gate is enforced in the application layer at submit time,
-- not by a NOT NULL constraint here.
create table items (
    id                 varchar(36)  not null,
    sku                varchar(40)  not null,
    description        varchar(120),
    item_type          varchar(20)  not null,
    status             varchar(20)  not null,
    base_uom           varchar(10),
    tracking_mode      varchar(20),
    perishable         bit          not null,
    shelf_life_days    int,
    category_id        varchar(36),
    hazmat_class       varchar(20),
    temperature_band   varchar(20),
    version            int          not null,
    created_by         varchar(100),
    created_at         datetime(6),
    updated_by         varchar(100),
    updated_at         datetime(6),
    primary key (id)
) engine=InnoDB;

alter table items add constraint uk_items_sku unique (sku);
