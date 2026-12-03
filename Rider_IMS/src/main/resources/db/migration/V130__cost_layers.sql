-- §4.1 cost layers: a tranche of received quantity at a unit cost, consumed FIFO/LIFO/weighted-
-- average/standard/specific-identification by ValuationService (BR-051). `id` is sized generously
-- (200) because layer ids aren't uniformly ULIDs -- weighted-average and standard-cost layers use
-- composite string ids ("WAVG:...", "STD:...": see CostingPortAdapter).
create table cost_layers (
    id                   varchar(200)   not null,
    item_id              varchar(36)    not null,
    legal_entity_id      varchar(36)    not null,
    site_id              varchar(36),
    serial_number        varchar(50),
    received_at          datetime(6),
    original_quantity    decimal(18,6),
    remaining_quantity   decimal(18,6),
    unit_cost            decimal(18,4),
    currency             varchar(3),
    source_movement_id   varchar(26),
    version              int            not null,
    primary key (id)
) engine=InnoDB;

create index ix_cost_layers_item_entity_remaining on cost_layers (item_id, legal_entity_id, remaining_quantity);
create index ix_cost_layers_serial on cost_layers (serial_number);
