-- Named, reusable money plans. A fee schedule, commission plan or referral plan can now be a NAMED PLAN (scope level PLAN): it has a
-- plan code and a vertical instead of a franchise, city or place, and an administrator gives it a name ("Gold commission"). Its
-- versions and periods work like every other scope. A franchise package PICKS a fee plan, a commission plan and a referral plan by
-- code instead of carrying its own fee, commission lines and referral rate, and a franchise opened from a package is LINKED to those
-- plans (it no longer gets copies): a new version of a named plan applies to every franchise linked to it from its start date.
-- Resolution order: the franchise's own rules, then its linked named plan, then city, place type, vertical and platform.
--
-- Packages lose their own fee, commission lines and referral columns. There are no live franchises yet; a package that existed
-- before keeps its name, application and agent places and follows the rules that apply until a plan is picked for it.
-- Every new row carries tenant_id and every query filters on it.

-- 1. The plan code is part of the scope of every scoped rule table (empty for every level but PLAN). Payout rules share the scope
--    SQL, so they get the column too, but they cannot be named plans.
alter table franchise_fee_schedule add column plan_code varchar(60) not null default '';
alter table commission_plan add column plan_code varchar(60) not null default '';
alter table referral_plan add column plan_code varchar(60) not null default '';
alter table payout_rule add column plan_code varchar(60) not null default '';

alter table franchise_fee_schedule drop constraint ck_fee_schedule_scope;
alter table franchise_fee_schedule add constraint ck_fee_schedule_scope
    check (scope_level in ('FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM'));
alter table franchise_fee_schedule add constraint ck_fee_schedule_plan
    check ((scope_level = 'PLAN' and plan_code <> '' and vertical <> '' and franchise_id = '' and city_code = '')
        or (scope_level <> 'PLAN' and plan_code = ''));
alter table franchise_fee_schedule drop constraint uk_fee_schedule;
alter table franchise_fee_schedule add constraint uk_fee_schedule
    unique (tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, rule_version);
drop index idx_fee_schedule_scope;
create index idx_fee_schedule_scope on franchise_fee_schedule (tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, effective_from);

alter table commission_plan drop constraint ck_commission_plan_scope;
alter table commission_plan add constraint ck_commission_plan_scope
    check (scope_level in ('FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL', 'VERTICAL', 'PLATFORM'));
alter table commission_plan add constraint ck_commission_plan_plan
    check ((scope_level = 'PLAN' and plan_code <> '' and vertical <> '' and franchise_id = '' and city_code = '')
        or (scope_level <> 'PLAN' and plan_code = ''));
alter table commission_plan drop constraint uk_commission_plan;
alter table commission_plan add constraint uk_commission_plan
    unique (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, plan_version);
drop index idx_commission_plan_scope;
create index idx_commission_plan_scope
    on commission_plan (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, effective_from);

alter table referral_plan drop constraint ck_referral_plan_scope;
alter table referral_plan add constraint ck_referral_plan_scope
    check (scope_level in ('FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'VERTICAL', 'PLATFORM'));
alter table referral_plan add constraint ck_referral_plan_plan
    check ((scope_level = 'PLAN' and plan_code <> '' and vertical <> '' and franchise_id = '' and city_code = '')
        or (scope_level <> 'PLAN' and plan_code = ''));
alter table referral_plan drop constraint uk_referral_plan;
alter table referral_plan add constraint uk_referral_plan
    unique (tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, rule_version);
drop index idx_referral_plan_scope;
create index idx_referral_plan_scope on referral_plan (tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, effective_from);

-- Payout rules are never named plans: the scope check is unchanged and the code stays empty.
alter table payout_rule add constraint ck_payout_rule_plan check (plan_code = '');

-- 2. The catalogue of named plans: one row per organization, kind and code, with the name people see and the application it is for.
create table named_money_plan (
    id               varchar(64)   primary key,
    tenant_id        varchar(64)   not null,
    kind             varchar(20)   not null,
    plan_code        varchar(60)   not null,
    name             varchar(120)  not null,
    application_code varchar(100)  not null,
    created_by       varchar(64),
    created_at       timestamp(6)  not null,
    updated_at       timestamp(6)  not null,
    version          bigint        not null default 0,
    constraint ck_named_money_plan_kind check (kind in ('FEE_SCHEDULE', 'COMMISSION_PLAN', 'REFERRAL_PLAN')),
    constraint uk_named_money_plan_code unique (tenant_id, kind, plan_code)
);
-- A name is unique per organization and kind, ignoring case.
create unique index uk_named_money_plan_name on named_money_plan (tenant_id, kind, lower(name));
create index idx_named_money_plan_list on named_money_plan (tenant_id, kind, application_code);

-- 3. A package picks named plans instead of carrying its own terms (a blank pick: the rules that apply).
alter table franchise_package_template add column fee_plan_code varchar(60);
alter table franchise_package_template add column commission_plan_code varchar(60);
alter table franchise_package_template add column referral_plan_code varchar(60);
drop table franchise_package_template_line;
alter table franchise_package_template
    drop column fee_type,
    drop column fee_amount,
    drop column fee_percentage_bp,
    drop column percentage_base,
    drop column fee_min_amount,
    drop column fee_max_amount,
    drop column gst_treatment,
    drop column gst_rate_bp,
    drop column currency,
    drop column referral_value_type,
    drop column referral_basis_points,
    drop column referral_fixed_amount,
    drop column referral_min_amount,
    drop column referral_max_amount,
    drop column max_referrals_per_member;

-- 4. Which named plans an application of a franchise follows: one row per franchise, application and kind.
create table franchise_plan_link (
    tenant_id        varchar(64)   not null,
    franchise_id     varchar(64)   not null references franchise (id),
    application_code varchar(100)  not null,
    kind             varchar(20)   not null,
    plan_code        varchar(60)   not null,
    created_by       varchar(64),
    created_at       timestamp(6)  not null,
    primary key (tenant_id, franchise_id, application_code, kind),
    constraint ck_franchise_plan_link_kind check (kind in ('FEE_SCHEDULE', 'COMMISSION_PLAN', 'REFERRAL_PLAN'))
);
create index idx_franchise_plan_link_plan on franchise_plan_link (tenant_id, kind, plan_code);
