-- Demand votes for places no franchise serves yet (docs/OPERATING_MODEL_DESIGN.md, section 5): one vote per person, place and
-- application in an organization, with what the person wants there (the service, to work there, to run the franchise). The
-- votes stay as history once a franchise opens there. Every read filters on tenant_id. The unique key makes a repeated vote a
-- no-op and serves the per-person lookup; the second index serves the planning view's filter (application, period).
create table location_demand_vote (
    id               varchar(64)  primary key,
    tenant_id        varchar(64)  not null,
    location_id      varchar(64)  not null references location (id),
    application_code varchar(100) not null,
    user_id          varchar(100) not null,
    intent           varchar(20)  not null,
    created_at       timestamptz  not null,
    constraint uk_location_demand_vote unique (tenant_id, location_id, application_code, user_id),
    constraint ck_location_demand_vote_intent check (intent in ('CUSTOMER', 'PROVIDER', 'PARTNER'))
);

create index idx_location_demand_vote_planning on location_demand_vote (tenant_id, application_code, created_at);
