-- Franchise core: money rules as data (fee schedule, commission plans, referral plans, payout rules), payout requests, and the
-- outbox of audit events. Every table carries tenant_id and every query filters on it.
--
-- A rule applies to a SCOPE: FRANCHISE (franchise_id, optional vertical) > CITY_VERTICAL (city_code + vertical) > VERTICAL > PLATFORM.
-- Blank parts of a scope are '' (not null) so the unique keys below treat them as values. Rows are effective-dated and versioned
-- (rule_version / plan_version per scope); overlap inside one scope is refused by the service under an advisory lock.
-- A signed franchise or a posted ledger entry keeps the plan_id + plan_version it was computed with (ledger_entry already stores both).

-- ---- Commission plans: scope, GST treatment (replaces gst_rate / gst_inclusive), cashback, agent bounds, line value types ----------

alter table commission_plan add column scope_level varchar(20) not null default 'VERTICAL';
alter table commission_plan add column franchise_id varchar(64) not null default '';
alter table commission_plan add column city_code varchar(20) not null default '';
alter table commission_plan add column gst_rate_bp integer;
alter table commission_plan add column gst_treatment varchar(20);
update commission_plan
   set gst_rate_bp = case when gst_rate > 0 then cast(round(gst_rate * 10000) as integer) end,
       gst_treatment = case when gst_rate <= 0 then 'NOT_APPLICABLE' when gst_inclusive then 'INCLUSIVE' else 'EXCLUSIVE' end;
alter table commission_plan alter column gst_treatment set not null;
alter table commission_plan drop column gst_rate;
alter table commission_plan drop column gst_inclusive;
alter table commission_plan add column cashback_condition varchar(20) not null default 'ALWAYS';
alter table commission_plan add column unearned_cashback_party varchar(30) not null default 'PLATFORM';
alter table commission_plan add column agent_min_bp integer;
alter table commission_plan add column agent_max_bp integer;
alter table commission_plan add column created_by varchar(64);
alter table commission_plan drop constraint uk_commission_plan;
alter table commission_plan add constraint uk_commission_plan unique (tenant_id, scope_level, franchise_id, city_code, vertical, plan_version);
alter table commission_plan add constraint ck_commission_plan_scope check (scope_level in ('FRANCHISE', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM'));
alter table commission_plan add constraint ck_commission_plan_gst check (gst_treatment in ('INCLUSIVE', 'EXCLUSIVE', 'NOT_APPLICABLE'));
alter table commission_plan add constraint ck_commission_plan_period check (effective_to is null or effective_to >= effective_from);
create index idx_commission_plan_scope on commission_plan (tenant_id, scope_level, franchise_id, city_code, vertical, effective_from);

alter table commission_plan_line add column value_type varchar(12) not null default 'PERCENTAGE';
alter table commission_plan_line add column fixed_amount numeric(14,2);
alter table commission_plan_line add column active boolean not null default true;
alter table commission_plan_line add constraint ck_commission_plan_line_type check (value_type in ('PERCENTAGE', 'FIXED'));

-- ---- Ledger: indexes for the list and statement filters ---------------------------------------------------------------------------
create index idx_ledger_party_ref on ledger_entry (tenant_id, party_ref, posted_at);
create index idx_ledger_event_type on ledger_entry (tenant_id, event_type, posted_at);

-- ---- Fee schedule (spec: franchise_fee_schedule) ----------------------------------------------------------------------------------
create table franchise_fee_schedule (
    id                varchar(64)   primary key,
    tenant_id         varchar(64)   not null,
    scope_level       varchar(20)   not null,
    franchise_id      varchar(64)   not null default '',
    city_code         varchar(20)   not null default '',
    vertical          varchar(100)  not null default '',
    fee_type          varchar(12)   not null,
    fee_amount        numeric(14,2),
    fee_percentage_bp integer,
    percentage_base   varchar(40),
    fee_min_amount    numeric(14,2),
    fee_max_amount    numeric(14,2),
    gst_treatment     varchar(20)   not null,
    gst_rate_bp       integer,
    currency          varchar(3)    not null,
    max_agents        integer,
    max_members       integer,
    rule_version      integer       not null,
    effective_from    date          not null,
    effective_to      date,
    version           bigint        not null default 0,
    created_by        varchar(64),
    created_at        timestamp(6)  not null,
    updated_at        timestamp(6)  not null,
    constraint uk_fee_schedule unique (tenant_id, scope_level, franchise_id, city_code, vertical, rule_version),
    constraint ck_fee_schedule_scope check (scope_level in ('FRANCHISE', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM')),
    constraint ck_fee_schedule_type check (fee_type in ('FIXED', 'PERCENTAGE')),
    constraint ck_fee_schedule_gst check (gst_treatment in ('INCLUSIVE', 'EXCLUSIVE', 'NOT_APPLICABLE')),
    constraint ck_fee_schedule_value check ((fee_type = 'FIXED' and fee_amount > 0 and fee_percentage_bp is null)
                                         or (fee_type = 'PERCENTAGE' and fee_amount is null and fee_percentage_bp between 1 and 10000)),
    constraint ck_fee_schedule_caps check (fee_min_amount is null or fee_max_amount is null or fee_min_amount <= fee_max_amount),
    constraint ck_fee_schedule_period check (effective_to is null or effective_to >= effective_from)
);
create index idx_fee_schedule_scope on franchise_fee_schedule (tenant_id, scope_level, franchise_id, city_code, vertical, effective_from);

-- ---- Referral plans ---------------------------------------------------------------------------------------------------------------
create table referral_plan (
    id                       varchar(64)   primary key,
    tenant_id                varchar(64)   not null,
    scope_level              varchar(20)   not null,
    franchise_id             varchar(64)   not null default '',
    city_code                varchar(20)   not null default '',
    vertical                 varchar(100)  not null default '',
    value_type               varchar(12)   not null,
    basis_points             integer       not null default 0,
    fixed_amount             numeric(14,2),
    min_amount               numeric(14,2),
    max_amount               numeric(14,2),
    levels                   integer       not null default 1,
    max_referrals_per_member integer,
    rule_version             integer       not null,
    effective_from           date          not null,
    effective_to             date,
    version                  bigint        not null default 0,
    created_by               varchar(64),
    created_at               timestamp(6)  not null,
    updated_at               timestamp(6)  not null,
    constraint uk_referral_plan unique (tenant_id, scope_level, franchise_id, city_code, vertical, rule_version),
    constraint ck_referral_plan_scope check (scope_level in ('FRANCHISE', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM')),
    constraint ck_referral_plan_type check (value_type in ('FIXED', 'PERCENTAGE')),
    constraint ck_referral_plan_levels check (levels = 1),
    constraint ck_referral_plan_period check (effective_to is null or effective_to >= effective_from)
);
create index idx_referral_plan_scope on referral_plan (tenant_id, scope_level, franchise_id, city_code, vertical, effective_from);

-- ---- Payout rules: minimum payout and payout fee ----------------------------------------------------------------------------------
create table payout_rule (
    id                varchar(64)   primary key,
    tenant_id         varchar(64)   not null,
    scope_level       varchar(20)   not null,
    franchise_id      varchar(64)   not null default '',
    city_code         varchar(20)   not null default '',
    vertical          varchar(100)  not null default '',
    minimum_amount    numeric(14,2),
    fee_type          varchar(12),
    fee_amount        numeric(14,2),
    fee_percentage_bp integer,
    percentage_base   varchar(40),
    fee_min_amount    numeric(14,2),
    fee_max_amount    numeric(14,2),
    gst_treatment     varchar(20),
    gst_rate_bp       integer,
    currency          varchar(3)    not null,
    rule_version      integer       not null,
    effective_from    date          not null,
    effective_to      date,
    version           bigint        not null default 0,
    created_by        varchar(64),
    created_at        timestamp(6)  not null,
    updated_at        timestamp(6)  not null,
    constraint uk_payout_rule unique (tenant_id, scope_level, franchise_id, city_code, vertical, rule_version),
    constraint ck_payout_rule_scope check (scope_level in ('FRANCHISE', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM')),
    constraint ck_payout_rule_period check (effective_to is null or effective_to >= effective_from)
);
create index idx_payout_rule_scope on payout_rule (tenant_id, scope_level, franchise_id, city_code, vertical, effective_from);

-- ---- Payout requests (spec: payout_request). Approval records a status only; nothing is paid. ----------------------------------------
create table payout_request (
    id             varchar(64)   primary key,
    tenant_id      varchar(64)   not null,
    franchise_id   varchar(64)   not null references franchise (id),
    party          varchar(30)   not null,
    party_user_id  varchar(64)   not null,
    amount         numeric(14,2) not null,
    currency       varchar(3)    not null,
    fee_net        numeric(14,2) not null,
    fee_gst        numeric(14,2) not null,
    fee_gross      numeric(14,2) not null,
    payable        numeric(14,2) not null,
    status         varchar(12)   not null,
    requested_by   varchar(64)   not null,
    approved_by    varchar(64),
    decided_at     timestamp(6),
    decision_note  varchar(500),
    rule_id        varchar(64),
    rule_version   integer,
    gateway_ref    varchar(100),
    failure_reason varchar(500),
    version        bigint        not null default 0,
    created_at     timestamp(6)  not null,
    updated_at     timestamp(6)  not null,
    constraint ck_payout_request_status check (status in ('REQUESTED', 'APPROVED', 'REJECTED')),
    constraint ck_payout_request_amount check (amount > 0 and payable > 0)
);
create index idx_payout_request_status on payout_request (tenant_id, status, created_at desc);
create index idx_payout_request_person on payout_request (tenant_id, party_user_id, created_at desc);
create index idx_payout_request_franchise on payout_request (tenant_id, franchise_id, party, party_user_id, status);

-- ---- Outbox of audit events waiting to be pushed to Rider_AuditService (same shape as Rider_UAM's) --------------------------------------
create table central_audit_outbox (
    event_id        varchar(64)  primary key,
    tenant_id       varchar(64),
    payload         text         not null,
    attempts        integer      not null default 0,
    created_at      timestamp(6) not null,
    next_attempt_at timestamp(6) not null,
    locked_until    timestamp(6),
    lock_token      varchar(64)
);
create index idx_central_audit_outbox_due on central_audit_outbox (next_attempt_at);
create index idx_central_audit_outbox_created on central_audit_outbox (created_at);
