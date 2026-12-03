-- §5.3 goods receipt & putaway (RCV). ReceiptDocument (receipt header) and its embedded list of
-- ReceiptLine value objects (receipt_lines, ordered via line_index — Hibernate @ElementCollection
-- @OrderColumn — since lines are addressed by list index elsewhere, e.g. releaseFromQuarantine).
-- `created_by`/`created_at`/`updated_by`/`updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused identically elsewhere.
create table receipts (
    id                 varchar(36)   not null,
    reference          varchar(30)   not null,
    source_type        varchar(20)   not null,
    source_ref         varchar(60),
    legal_entity_id    varchar(36)   not null,
    site_id            varchar(36)   not null,
    supplier_ref       varchar(60),
    blind_reason       varchar(500),
    blind_approver     varchar(100),
    state              varchar(20)   not null,
    movement_set_id    varchar(36),
    version            int           not null,
    created_by         varchar(100),
    created_at         datetime(6),
    updated_by         varchar(100),
    updated_at         datetime(6),
    primary key (id)
) engine=InnoDB;

create table receipt_lines (
    receipt_id                 varchar(36)   not null,
    line_index                 int           not null,
    item_id                    varchar(36),
    expected_quantity          decimal(18,6),
    received_quantity          decimal(18,6),
    lot                        varchar(30),
    serial                     varchar(50),
    expiry_date                date,
    unit_cost                  decimal(18,4),
    dest_location_id           varchar(36),
    requires_inspection        bit           not null,
    over_tolerance_approved    bit           not null,
    over_tolerance_approver    varchar(100),
    damaged                    bit           not null,
    notes                      varchar(500),
    primary key (receipt_id, line_index)
) engine=InnoDB;

alter table receipt_lines add constraint fk_receipt_lines_receipt foreign key (receipt_id) references receipts (id);
