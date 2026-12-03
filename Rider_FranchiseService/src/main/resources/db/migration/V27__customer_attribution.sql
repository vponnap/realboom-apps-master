-- Who brought a customer in (docs/FRANCHISE_PLAN.md, step 6, decision D6): per organization and application, the franchise, the
-- agent and the referrer a customer is attributed to. Written by the apps through the internal attribution endpoint (an agent
-- adding a customer, a referral or franchise code at sign-up) and read when a sale names its customer, so the AGENT and REFERRER
-- shares go to these people when the caller names none. Every row carries tenant_id and every query filters on it.
create table customer_attribution (
    tenant_id        varchar(64)  not null,
    application_code varchar(100) not null,
    customer_user_id varchar(64)  not null,
    franchise_id     varchar(64),
    agent_user_id    varchar(64),
    referrer_user_id varchar(64),
    source           varchar(30)  not null,
    attributed_at    timestamptz  not null,
    updated_at       timestamptz  not null,
    constraint pk_customer_attribution primary key (tenant_id, application_code, customer_user_id),
    constraint ck_customer_attribution_source check (source in ('AGENT_CREATED', 'REFERRAL_CODE', 'FRANCHISE_CODE', 'BACKFILL'))
);
-- An agent's or a franchise's customers.
create index idx_customer_attribution_agent on customer_attribution (tenant_id, agent_user_id);
create index idx_customer_attribution_franchise on customer_attribution (tenant_id, franchise_id);
