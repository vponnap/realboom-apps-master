-- The event type catalog (docs/FRANCHISE_PLAN.md, step 5): the kinds of business event an application posts to the ledger and a
-- commission plan may be set for. A row with no tenant_id is shared by every organization; an organization's own row (tenant_id
-- set) either adds an event type of its own or overrides a shared one with the same code (for example to switch it off there).
-- location_based says that the application's sales are routed by place, so a franchise for that application needs a place.
-- Codes are upper case, digits and underscores, as commission_plan.event_type (V21). Existing rows elsewhere are not touched:
-- ops/event-type-catalog-report.sql lists plans and ledger entries that name a code missing from this catalog.
create table event_type (
    id               varchar(64)  not null,
    tenant_id        varchar(64),
    code             varchar(60)  not null,
    application_code varchar(100) not null,
    description      varchar(300) not null default '',
    location_based   boolean      not null default false,
    active           boolean      not null default true,
    version          bigint       not null default 1,
    created_by       varchar(64),
    created_at       timestamptz  not null default now(),
    updated_by       varchar(64),
    updated_at       timestamptz  not null default now(),
    constraint pk_event_type primary key (id),
    constraint ck_event_type_code check (code ~ '^[A-Z0-9_]{1,60}$'),
    constraint ck_event_type_application check (application_code ~ '^[A-Z0-9_]{1,100}$')
);
-- One shared row per code, and one row per organization and code.
create unique index uk_event_type_shared on event_type (code) where tenant_id is null;
create unique index uk_event_type_tenant on event_type (tenant_id, code) where tenant_id is not null;
create index idx_event_type_application on event_type (application_code, active);

-- The shared catalog. Application codes are UAM's fixed application catalogue (ApplicationCatalogue). MATRIMONY_ONBOARDING_FEE is
-- what matrimonial-api posts today for an offline onboarding fee, so it is listed next to the planned MATRIMONY_OFFLINE_SALE.
insert into event_type (id, tenant_id, code, application_code, description, location_based, active) values
    ('shared-RIDE_COMPLETED', null, 'RIDE_COMPLETED', 'BESTRIDE_RIDER_APP', 'A finished ride', true, true),
    ('shared-MATRIMONY_SUBSCRIPTION', null, 'MATRIMONY_SUBSCRIPTION', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A matrimony subscription sold', false, true),
    ('shared-MATRIMONY_CREDIT_PACK', null, 'MATRIMONY_CREDIT_PACK', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A matrimony credit pack sold', false, true),
    ('shared-MATRIMONY_OFFLINE_SALE', null, 'MATRIMONY_OFFLINE_SALE', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A matrimony sale paid in cash to an agent', false, true),
    ('shared-MATRIMONY_ONBOARDING_FEE', null, 'MATRIMONY_ONBOARDING_FEE', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A matrimony onboarding fee collected offline', false, true),
    ('shared-MATRIMONY_ACTIVATION', null, 'MATRIMONY_ACTIVATION', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A matrimony customer activated by an agent', false, true),
    ('shared-MARRIAGE_CONFIRMED', null, 'MARRIAGE_CONFIRMED', 'PASUPU_KUMKUMA_MATRIMONY_APP', 'A marriage confirmed by both families', false, true),
    ('shared-FOOD_ORDER_DELIVERED', null, 'FOOD_ORDER_DELIVERED', 'FOOD_DELIVER_APP', 'A food order delivered', true, true),
    ('shared-PURCHASE_COMPLETED', null, 'PURCHASE_COMPLETED', 'ECOMMERCE_APP', 'A purchase completed', false, true);
