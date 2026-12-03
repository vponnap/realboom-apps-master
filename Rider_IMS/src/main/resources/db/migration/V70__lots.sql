-- §4.5/FR-TRC-001/002 lots: a batch of an item sharing manufacture/expiry attributes. `id` is the
-- composite key item_id + ':' + lot_number (lot_number is unique per item, not globally -- see
-- Lot's class comment), so the primary key on `id` alone already enforces that uniqueness.
-- `recall_id` is set while an open recall's scope includes this lot (BR-043) and hard-blocks every
-- subsequent movement. `created_by`/`created_at`/`updated_by`/`updated_at` back the shared
-- AuditInfo embeddable, as in V10.
create table lots (
    id                  varchar(100) not null,
    item_id             varchar(36)  not null,
    lot_number          varchar(30)  not null,
    manufacture_date    date,
    expiry_date         date,
    quality_status      varchar(20)  not null,
    supplier_lot        varchar(40),
    coa_document_ref    varchar(255),
    recall_id           varchar(36),
    version             int          not null,
    created_by          varchar(100),
    created_at          datetime(6),
    updated_by          varchar(100),
    updated_at          datetime(6),
    primary key (id)
) engine=InnoDB;

create index ix_lots_item on lots (item_id);
create index ix_lots_recall on lots (recall_id);

-- FR-TRC-002 genealogy for repacked/reworked/blended lots. No FK on parent_lot_id: a parent lot
-- referenced here may not (yet) have its own explicit row for every edge case, so this stays an
-- indexed plain varchar rather than a foreign key.
create table lot_parent_lots (
    lot_id         varchar(100) not null,
    parent_lot_id  varchar(100) not null
) engine=InnoDB;

alter table lot_parent_lots add constraint fk_lot_parent_lots_lot foreign key (lot_id) references lots (id);

create index ix_lot_parent_lots_parent on lot_parent_lots (parent_lot_id);
