-- §5.5/§6.5 outbound order picking, packing & shipping (OUT). OutboundOrder (order header) and its
-- embedded list of OutboundOrderLine value objects (outbound_order_lines, ordered via line_index —
-- Hibernate @ElementCollection @OrderColumn — since lines are addressed by list index elsewhere in
-- the application, mirroring receipts/receipt_lines). `created_by`/`created_at`/`updated_by`/
-- `updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused identically elsewhere.
create table outbound_orders (
    id                         varchar(36)    not null,
    channel                    varchar(20)    not null,
    source_ref                 varchar(60),
    legal_entity_id            varchar(36)    not null,
    site_id                    varchar(36)    not null,
    customer_ref               varchar(255),
    priority                   int            not null,
    promised_date              date,
    state                      varchar(20)    not null,
    wave_id                    varchar(255),
    sscc                       varchar(30),
    despatch_movement_set_id   varchar(36),
    version                    int            not null,
    created_by                 varchar(100),
    created_at                 datetime(6),
    updated_by                 varchar(100),
    updated_at                 datetime(6),
    primary key (id)
) engine=InnoDB;

create table outbound_order_lines (
    outbound_order_id      varchar(36)   not null,
    line_index             int           not null,
    item_id                varchar(36),
    quantity               decimal(18,6),
    allocated_location_id  varchar(36),
    allocated_lot          varchar(30),
    allocated_serial       varchar(50),
    picked_quantity        decimal(18,6),
    short_picked           bit           not null,
    packed_quantity        decimal(18,6),
    backordered            bit           not null,
    notes                  varchar(500),
    primary key (outbound_order_id, line_index)
) engine=InnoDB;

alter table outbound_order_lines add constraint fk_outbound_order_lines_order foreign key (outbound_order_id) references outbound_orders (id);
