-- Franchise package templates: reusable starting terms of a franchise for one application (the vertical) of one organization.
-- A template holds suggested agent places and fee, the commission lines and the referral rate. Opening a franchise from a template
-- COPIES these values into the franchise's own plans (scope FRANCHISE), so a later change of a template never touches a franchise.
-- Every row carries tenant_id and every query filters on it. A fresh environment has no template; an administrator adds them
-- (or loads the optional ops/example-package-templates.sql).

create table franchise_package_template (
    id                       varchar(64)   primary key,
    tenant_id                varchar(64)   not null,
    name                     varchar(120)  not null,
    application_code         varchar(100)  not null,
    description              varchar(500),
    active                   boolean       not null default true,
    agent_places             integer       not null,
    fee_type                 varchar(12)   not null,
    fee_amount               numeric(14,2),
    fee_percentage_bp        integer,
    percentage_base          varchar(40),
    fee_min_amount           numeric(14,2),
    fee_max_amount           numeric(14,2),
    gst_treatment            varchar(20)   not null,
    gst_rate_bp              integer,
    currency                 varchar(3),
    referral_value_type      varchar(12),
    referral_basis_points    integer,
    referral_fixed_amount    numeric(14,2),
    referral_min_amount      numeric(14,2),
    referral_max_amount      numeric(14,2),
    max_referrals_per_member integer,
    version                  bigint        not null default 0,
    created_by               varchar(64),
    created_at               timestamp(6)  not null,
    updated_at               timestamp(6)  not null,
    constraint ck_package_template_places check (agent_places >= 1),
    constraint ck_package_template_fee_type check (fee_type in ('FIXED', 'PERCENTAGE')),
    constraint ck_package_template_gst check (gst_treatment in ('INCLUSIVE', 'EXCLUSIVE', 'NOT_APPLICABLE')),
    constraint ck_package_template_referral_type check (referral_value_type is null or referral_value_type in ('FIXED', 'PERCENTAGE'))
);
-- The name is unique per organization, ignoring case.
create unique index uk_package_template_name on franchise_package_template (tenant_id, lower(name));
create index idx_package_template_list on franchise_package_template (tenant_id, application_code, active);

create table franchise_package_template_line (
    template_id  varchar(64)   not null references franchise_package_template (id) on delete cascade,
    tenant_id    varchar(64)   not null,
    party        varchar(30)   not null,
    value_type   varchar(12)   not null default 'PERCENTAGE',
    basis_points integer       not null default 0,
    fixed_amount numeric(14,2),
    min_amount   numeric(14,2),
    max_amount   numeric(14,2),
    active       boolean       not null default true,
    primary key (template_id, party),
    constraint ck_package_template_line_type check (value_type in ('PERCENTAGE', 'FIXED'))
);
create index idx_package_template_line_tenant on franchise_package_template_line (tenant_id, template_id);
