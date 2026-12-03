-- Demand alert (docs/OPERATING_MODEL_DESIGN.md, section 5): when a place no franchise covers reaches the organization's vote
-- threshold for an application, the organization is told once, and not again for that place and application until its repeat
-- period has passed. One row per organization, place and application keeps when it was last reported; the claim is a single
-- conditional upsert on the primary key, so several instances never report the same place twice.
create table demand_alert_sent (
    tenant_id        varchar(64)  not null,
    location_id      varchar(64)  not null references location (id),
    application_code varchar(100) not null,
    votes            bigint       not null,
    alerted_at       timestamptz  not null,
    primary key (tenant_id, location_id, application_code)
);

-- The alert reads every organization's recent votes, and then one organization's votes in a period, whatever the application.
create index idx_location_demand_vote_recent on location_demand_vote (created_at, tenant_id);
create index idx_location_demand_vote_tenant_time on location_demand_vote (tenant_id, created_at);
