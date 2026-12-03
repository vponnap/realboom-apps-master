-- Rider_FranchiseService schema (PostgreSQL). Every table carries tenant_id and every query filters on it.
-- franchise.id keeps the id the franchise had as a Rider_UAM org_unit, so tokens and other services' references stay valid.

create table franchise (
    id             varchar(64)  primary key,
    tenant_id      varchar(64)  not null,
    code           varchar(50)  not null,
    owner_user_id  varchar(64)  not null,
    status         varchar(20)  not null default 'ACTIVE',
    version        bigint       not null default 0,
    created_at     timestamp(6) not null,
    updated_at     timestamp(6) not null,
    constraint ck_franchise_status check (status in ('ACTIVE', 'SUSPENDED', 'CLOSED'))
);
create unique index uk_franchise_code on franchise (tenant_id, upper(code));
create index idx_franchise_owner on franchise (tenant_id, owner_user_id);

-- What a franchise takes for one application: its fee and its number of agent places.
create table franchise_application (
    id               varchar(64)   primary key,
    tenant_id        varchar(64)   not null,
    franchise_id     varchar(64)   not null references franchise (id),
    application_code varchar(100)  not null,
    agent_limit      integer       not null,
    fee              numeric(14,2) not null,
    currency         varchar(3)    not null,
    version          bigint        not null default 0,
    created_at       timestamp(6)  not null,
    constraint uk_franchise_application unique (franchise_id, application_code)
);
create index idx_franchise_application_tenant on franchise_application (tenant_id, application_code);

-- A person placed in a franchise (an agent), working for one application. A place is used while status = ACTIVE.
create table franchise_member (
    id               varchar(64)  primary key,
    tenant_id        varchar(64)  not null,
    franchise_id     varchar(64)  not null references franchise (id),
    user_id          varchar(64)  not null,
    member_type      varchar(20)  not null default 'AGENT',
    application_code varchar(100) not null,
    role_code        varchar(100),
    status           varchar(20)  not null default 'ACTIVE',
    name             varchar(200) not null,
    email            varchar(200) not null,
    phone            varchar(50),
    onboarded_at     timestamp(6) not null,
    version          bigint       not null default 0,
    constraint uk_franchise_member unique (franchise_id, application_code, user_id),
    constraint ck_franchise_member_status check (status in ('ACTIVE', 'REMOVED'))
);
create index idx_franchise_member_franchise on franchise_member (tenant_id, franchise_id, application_code, status);
create index idx_franchise_member_user on franchise_member (tenant_id, user_id, status);

-- Franchise plans: the agent places and fee suggested when a franchise is opened for an application, optionally for a
-- country, a state and a city (a blank country is the application's general plan).
create table franchise_plan (
    id               varchar(64)   primary key,
    tenant_id        varchar(64)   not null,
    application_code varchar(100)  not null,
    country_code     varchar(2)    not null default '',
    country_name     varchar(100)  not null default '',
    state_code       varchar(10)   not null default '',
    state_name       varchar(100)  not null default '',
    city             varchar(100)  not null default '',
    district_code    varchar(20)   not null default '',
    agent_limit      integer       not null,
    fee              numeric(14,2) not null,
    currency         varchar(3)    not null,
    version          bigint        not null default 0,
    created_at       timestamp(6)  not null,
    updated_at       timestamp(6)  not null,
    constraint uk_franchise_plan unique (tenant_id, application_code, country_code, state_code, city)
);
create index idx_franchise_plan_tenant on franchise_plan (tenant_id, application_code);

-- The roles linked to each application: OWNER = every franchise owner gets all of them, AGENT = the owner picks one per agent.
create table franchise_agent_role (
    tenant_id        varchar(64)  not null,
    audience         varchar(10)  not null,
    application_code varchar(100) not null,
    role_code        varchar(100) not null,
    created_at       timestamp(6) not null,
    primary key (tenant_id, audience, application_code, role_code),
    constraint ck_franchise_agent_role_audience check (audience in ('OWNER', 'AGENT'))
);

-- ---- Commission engine (shadow mode: computed and recorded, nothing is paid) --------------------------------------

create table commission_plan (
    id               varchar(64)  primary key,
    tenant_id        varchar(64)  not null,
    vertical         varchar(100) not null,
    plan_version     integer      not null,
    effective_from   date         not null,
    effective_to     date,
    gst_rate         numeric(7,4) not null,
    gst_inclusive    boolean      not null,
    rounding_mode    varchar(20)  not null,
    remainder_party  varchar(30)  not null,
    version          bigint       not null default 0,
    created_at       timestamp(6) not null,
    updated_at       timestamp(6) not null,
    constraint uk_commission_plan unique (tenant_id, vertical, plan_version)
);
create index idx_commission_plan_effective on commission_plan (tenant_id, vertical, effective_from);

create table commission_plan_line (
    plan_id      varchar(64)   not null references commission_plan (id),
    tenant_id    varchar(64)   not null,
    party        varchar(30)   not null,
    basis_points integer       not null,
    min_amount   numeric(14,2),
    max_amount   numeric(14,2),
    primary key (plan_id, party)
);

-- Append-only: a correction is a reversing entry (negative amount, reverses_entry_id set), never an update.
create table ledger_entry (
    id                varchar(64)   primary key,
    tenant_id         varchar(64)   not null,
    franchise_id      varchar(64)   not null references franchise (id),
    event_id          varchar(100)  not null,
    event_type        varchar(60)   not null,
    party             varchar(30)   not null,
    party_ref         varchar(100)  not null,
    amount            numeric(14,2) not null,
    currency          varchar(3)    not null,
    plan_id           varchar(64)   not null,
    plan_version      integer       not null,
    posted_at         timestamp(6)  not null,
    reverses_entry_id varchar(64),
    constraint uk_ledger_idempotency unique (tenant_id, event_id, party, party_ref)
);
create index idx_ledger_franchise on ledger_entry (tenant_id, franchise_id, posted_at);
create index idx_ledger_reverses on ledger_entry (tenant_id, reverses_entry_id);

create function ledger_entry_append_only() returns trigger as $$
begin
    raise exception 'ledger_entry is append-only: post a reversing entry instead';
end;
$$ language plpgsql;

create trigger trg_ledger_entry_append_only before update or delete on ledger_entry
    for each row execute function ledger_entry_append_only();
