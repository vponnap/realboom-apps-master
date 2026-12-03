-- FR-VAL-005 purchase price variance: (actual - standard) * quantity, recorded whenever a
-- STANDARD-costed item is received off-standard.
create table purchase_price_variances (
    id                   varchar(36)    not null,
    item_id              varchar(36)    not null,
    legal_entity_id      varchar(36)    not null,
    quantity             decimal(18,6),
    standard_cost        decimal(18,4),
    actual_cost          decimal(18,4),
    variance             decimal(18,4),
    source_movement_id   varchar(26),
    occurred_at          datetime(6),
    primary key (id)
) engine=InnoDB;

create index ix_purchase_price_variances_item_entity on purchase_price_variances (item_id, legal_entity_id);
