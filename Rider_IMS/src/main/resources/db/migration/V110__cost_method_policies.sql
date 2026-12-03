-- FR-VAL-001 cost method policy: default costing method per legal entity, with per-item overrides
-- kept in a separate element-collection table (cost_method_policy_overrides). No AuditInfo
-- embeddable here -- CostMethodPolicy doesn't carry one (see its class comment).
create table cost_method_policies (
    legal_entity_id  varchar(36)  not null,
    default_method   varchar(30)  not null,
    version          int          not null,
    primary key (legal_entity_id)
) engine=InnoDB;

create table cost_method_policy_overrides (
    legal_entity_id  varchar(36)  not null,
    item_id          varchar(36)  not null,
    cost_method      varchar(30)  not null,
    primary key (legal_entity_id, item_id)
) engine=InnoDB;

alter table cost_method_policy_overrides
    add constraint fk_cost_method_policy_overrides_policy
    foreign key (legal_entity_id) references cost_method_policies (legal_entity_id);
