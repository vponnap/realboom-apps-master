-- V32: driver subscriptions (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, decisions D5-D8 and D11).
--
-- driver_subscription_plan: what an organization (franchise_id null) or one of its franchises charges its drivers per period
-- (DAILY, WEEKLY, MONTHLY), with the cashback the platform gives back the next day. A franchise plan replaces the organization's
-- plan of the same period for that franchise's drivers.
-- driver_subscription: one per driver per organization; the period paid up to, the plan for the next renewal, auto-renew and why
-- it is blocked (dues over the organization's limit, payment refused, plan gone).
-- driver_subscription_charge: one row per period charged (unique per subscription and period start, so a renewal is charged once
-- however often the job runs), with the cashback due the next Asia/Kolkata day and whether it was credited.
-- Jobs claim rows with a lease (lease_until + lease_token, "for update skip locked"), so several instances never work on the same
-- row and a crashed instance's claim runs out. Every row carries tenant_id and every query filters on it.
-- Nothing existing is read, changed or deleted.

create table driver_subscription_plan (
    id               varchar(64)   primary key,
    tenant_id        varchar(64)   not null,
    franchise_id     varchar(64),
    name             varchar(100)  not null,
    period           varchar(10)   not null,
    price            numeric(14,2) not null,
    currency         varchar(3)    not null,
    cashback_percent numeric(5,2)  not null default 50,
    active           boolean       not null default true,
    effective_from   date          not null,
    effective_to     date,
    version          bigint        not null default 0,
    created_by       varchar(64),
    created_at       timestamptz   not null,
    updated_by       varchar(64),
    updated_at       timestamptz   not null,
    constraint ck_driver_subscription_plan_period check (period in ('DAILY', 'WEEKLY', 'MONTHLY')),
    constraint ck_driver_subscription_plan_price check (price > 0),
    constraint ck_driver_subscription_plan_cashback check (cashback_percent >= 0 and cashback_percent <= 100),
    constraint ck_driver_subscription_plan_dates check (effective_to is null or effective_to >= effective_from)
);
create index idx_driver_subscription_plan_scope on driver_subscription_plan (tenant_id, franchise_id, period, active);

create table driver_subscription (
    id                   varchar(64)  primary key,
    tenant_id            varchar(64)  not null,
    driver_user_id       varchar(64)  not null,
    franchise_id         varchar(64),
    plan_id              varchar(64)  not null references driver_subscription_plan (id),
    next_plan_id         varchar(64)  references driver_subscription_plan (id),
    status               varchar(20)  not null,
    auto_renew           boolean      not null default true,
    current_period_start date,
    current_period_end   date,
    blocked_reason       varchar(30),
    reminder_sent_for    date,
    lease_until          timestamptz,
    lease_token          varchar(36),
    version              bigint       not null default 0,
    created_at           timestamptz  not null,
    updated_at           timestamptz  not null,
    constraint uk_driver_subscription_driver unique (tenant_id, driver_user_id),
    constraint ck_driver_subscription_status check (status in ('ACTIVE', 'BLOCKED_DUES', 'EXPIRED')),
    constraint ck_driver_subscription_period check (current_period_end is null or current_period_end > current_period_start)
);
-- the renewal and reminder jobs read the subscriptions whose period ends soon, by status
create index idx_driver_subscription_due on driver_subscription (status, current_period_end);
create index idx_driver_subscription_list on driver_subscription (tenant_id, status, updated_at desc);
create index idx_driver_subscription_franchise on driver_subscription (tenant_id, franchise_id, updated_at desc);

create table driver_subscription_charge (
    id                   varchar(64)   primary key,
    tenant_id            varchar(64)   not null,
    subscription_id      varchar(64)   not null references driver_subscription (id),
    driver_user_id       varchar(64)   not null,
    franchise_id         varchar(64),
    plan_id              varchar(64)   not null references driver_subscription_plan (id),
    period_start         date          not null,
    period_end           date          not null,
    amount               numeric(14,2) not null,
    currency             varchar(3)    not null,
    cashback_amount      numeric(14,2) not null,
    event_id             varchar(200)  not null,
    status               varchar(20)   not null,
    cashback_due_on      date          not null,
    cashback_status      varchar(20)   not null,
    cashback_credited_at timestamptz,
    lease_until          timestamptz,
    lease_token          varchar(36),
    created_at           timestamptz   not null,
    charged_at           timestamptz,
    constraint uk_driver_subscription_charge_period unique (tenant_id, subscription_id, period_start),
    constraint uk_driver_subscription_charge_event unique (tenant_id, event_id),
    constraint ck_driver_subscription_charge_status check (status in ('CHARGED', 'QUEUED', 'FAILED')),
    constraint ck_driver_subscription_charge_cashback check (cashback_status in ('PENDING', 'CREDITED', 'NONE')),
    constraint ck_driver_subscription_charge_amount check (amount > 0 and cashback_amount >= 0 and cashback_amount <= amount)
);
create index idx_driver_subscription_charge_history on driver_subscription_charge (tenant_id, subscription_id, period_start desc);
-- the cashback job reads the charges whose cashback is due
create index idx_driver_subscription_charge_cashback on driver_subscription_charge (cashback_due_on)
    where cashback_status = 'PENDING';
