-- §4.2/§7.5 BR-052 standard costs: the standard an item is carried at under the STANDARD costing
-- method, per (item, entity). `id` is the composite "itemId:legalEntityId" built by
-- StandardCost.idOf.
create table standard_costs (
    id               varchar(100)   not null,
    item_id          varchar(36)    not null,
    legal_entity_id  varchar(36)    not null,
    cost             decimal(18,4)  not null,
    currency         varchar(3),
    effective_from   date,
    version          int            not null,
    primary key (id)
) engine=InnoDB;

create index ix_standard_costs_item_entity on standard_costs (item_id, legal_entity_id);
