-- §5.8 Replenishment (RPL). ReplenishmentPolicy: min/max, reorder-point, EOQ, and
-- period-order-quantity policies at item-site level (FR-RPL-001), one row per item per site,
-- keyed by `item_id + ":" + site_id`. ReplenishmentProposal: purchase/transfer proposals with
-- every calculation input retained for explainability (FR-RPL-006). `created_by`/`created_at`/
-- `updated_by`/`updated_at` back the shared AuditInfo embeddable
-- (com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable), reused identically elsewhere.
create table replenishment_policies (
    id                       varchar(100)   not null,
    item_id                  varchar(36)    not null,
    site_id                  varchar(36)    not null,
    policy_type              varchar(30)    not null,
    min_level                decimal(18,6),
    max_level                decimal(18,6),
    reorder_point            decimal(18,6),
    reorder_quantity         decimal(18,6),
    order_period_days        int,
    average_daily_demand     decimal(18,6),
    demand_std_dev_daily     decimal(18,6),
    lead_time_days           int,
    lead_time_std_dev_days   int,
    target_service_level     decimal(5,4),
    moq                      decimal(18,6),
    order_multiple           decimal(18,6),
    version                  int            not null,
    created_by               varchar(100),
    created_at               datetime(6),
    updated_by               varchar(100),
    updated_at               datetime(6),
    primary key (id)
) engine=InnoDB;

create table replenishment_proposals (
    id                       varchar(36)    not null,
    item_id                  varchar(36)    not null,
    site_id                  varchar(36)    not null,
    policy_id                varchar(100)   not null,
    proposal_type            varchar(20)    not null,
    source_site_id           varchar(36),
    on_hand                  decimal(18,6),
    reserved                 decimal(18,6),
    available                decimal(18,6),
    safety_stock             decimal(18,6),
    reorder_threshold        decimal(18,6),
    net_requirement          decimal(18,6),
    proposed_quantity        decimal(18,6),
    status                   varchar(20)    not null,
    planner_notes            varchar(500),
    released_transfer_id     varchar(36),
    version                  int            not null,
    created_by               varchar(100),
    created_at               datetime(6),
    updated_by               varchar(100),
    updated_at               datetime(6),
    primary key (id)
) engine=InnoDB;
