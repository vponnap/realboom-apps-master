-- OPTIONAL EXAMPLE, not run by the service and not a migration. A fresh environment has NO named plan and NO package template: an
-- administrator adds them in the franchise money-rule screens (fee schedule, commission plans, referral plans: scope "Named plan") and
-- the franchise package screens (or through the API, docs/FRANCHISE_CORE_API.md sections "Named plans" and "Package templates").
--
-- THESE PRESETS ARE EXAMPLES TO BE CONFIRMED BY THE OWNER. They only restate the example figures of docs/FRANCHISE_MODEL_SPEC.md
-- (sections 1 and 4); they are not market claims, not a recommendation, and they still need the legal and tax sign-off of spec section 10
-- (GST on the franchise fee and on cashback, owner invoicing, TDS). Every name starts with "EXAMPLE - " so they are never mistaken for
-- real plans or packages; change the figures, or switch a package off, before real use.
--
-- Named plans (scope PLAN, effective from :'from'):
--   fee plans         EXAMPLE - Matrimony fee, EXAMPLE - Ride fee      Rs 1,00,000 incl. 18% GST
--   commission plans  EXAMPLE - Matrimony, agent 10% / 15% / 20%      agent 10-20%, platform 10%, owner the remainder
--                     EXAMPLE - Ride commission                       member cashback 50%, customer pool 5%, platform 10%, owner the remainder (35%)
-- Packages, each picking a fee plan (its max agents, 20, are the agent places) and a commission plan; no referral plan (the spec default: referral 0):
--   EXAMPLE - Matrimony, agent 10% / 15% / 20%, EXAMPLE - Ride
-- (Food shares the ride figures in the spec: copy the Ride rows with application_code / vertical 'FOOD' if the owner wants the same preset.)
--
-- Usage (one organization):
--   psql "$FRANCHISE_DB_URL" -v ON_ERROR_STOP=1 -v tenant=default -v from=2026-11-01 -f ops/example-package-templates.sql
-- Safe to run once per organization: it stops on the unique plan code or package name if a preset already exists. Rows are written
-- exactly as the API would (lock version 0, version 1 of each plan, commission lines adding up to 10000 basis points with OWNER the remainder).

begin;

-- 1. The catalogue: the names people see.
insert into named_money_plan (id, tenant_id, kind, plan_code, name, application_code, created_at, updated_at, version)
select gen_random_uuid()::text, :'tenant', p.kind, p.code, p.name, p.app, now(), now(), 0
from (values
    ('FEE_SCHEDULE',    'EXAMPLE_MATRIMONY_FEE',      'EXAMPLE - Matrimony fee',            'MATRIMONY'),
    ('FEE_SCHEDULE',    'EXAMPLE_RIDE_FEE',           'EXAMPLE - Ride fee',                 'RIDE'),
    ('COMMISSION_PLAN', 'EXAMPLE_MATRIMONY_AGENT_10', 'EXAMPLE - Matrimony, agent 10%',     'MATRIMONY'),
    ('COMMISSION_PLAN', 'EXAMPLE_MATRIMONY_AGENT_15', 'EXAMPLE - Matrimony, agent 15%',     'MATRIMONY'),
    ('COMMISSION_PLAN', 'EXAMPLE_MATRIMONY_AGENT_20', 'EXAMPLE - Matrimony, agent 20%',     'MATRIMONY'),
    ('COMMISSION_PLAN', 'EXAMPLE_RIDE_COMMISSION',    'EXAMPLE - Ride commission',          'RIDE')
) as p(kind, code, name, app);

-- 2. The terms of the named fee plans.
insert into franchise_fee_schedule (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, fee_type, fee_amount, gst_treatment,
                                    gst_rate_bp, currency, max_agents, rule_version, effective_from, version, created_at, updated_at)
select gen_random_uuid()::text, :'tenant', 'PLAN', '', '', f.app, f.code, 'FIXED', 100000.00, 'INCLUSIVE', 1800, 'INR', 20, 1, cast(:'from' as date), 0, now(), now()
from (values ('MATRIMONY', 'EXAMPLE_MATRIMONY_FEE'), ('RIDE', 'EXAMPLE_RIDE_FEE')) as f(app, code);

-- 3. The terms of the named commission plans and their lines.
insert into commission_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_code, plan_version, effective_from, gst_rate_bp, gst_treatment,
                             rounding_mode, remainder_party, cashback_condition, unearned_cashback_party, agent_min_bp, agent_max_bp, version, created_at, updated_at)
select gen_random_uuid()::text, :'tenant', 'PLAN', '', '', c.app, c.code, 1, cast(:'from' as date), null, 'NOT_APPLICABLE', 'HALF_UP', 'OWNER', 'ALWAYS',
       'PLATFORM', c.agent_min, c.agent_max, 0, now(), now()
from (values
    ('MATRIMONY', 'EXAMPLE_MATRIMONY_AGENT_10', 1000, 2000),
    ('MATRIMONY', 'EXAMPLE_MATRIMONY_AGENT_15', 1000, 2000),
    ('MATRIMONY', 'EXAMPLE_MATRIMONY_AGENT_20', 1000, 2000),
    ('RIDE',      'EXAMPLE_RIDE_COMMISSION',    null, null)
) as c(app, code, agent_min, agent_max);

insert into commission_plan_line (plan_id, tenant_id, party, basis_points, value_type, active)
select p.id, :'tenant', l.party, l.bp, 'PERCENTAGE', true
from commission_plan p
join (values
    ('EXAMPLE_MATRIMONY_AGENT_10', 'AGENT', 1000), ('EXAMPLE_MATRIMONY_AGENT_10', 'PLATFORM', 1000), ('EXAMPLE_MATRIMONY_AGENT_10', 'OWNER', 8000),
    ('EXAMPLE_MATRIMONY_AGENT_15', 'AGENT', 1500), ('EXAMPLE_MATRIMONY_AGENT_15', 'PLATFORM', 1000), ('EXAMPLE_MATRIMONY_AGENT_15', 'OWNER', 7500),
    ('EXAMPLE_MATRIMONY_AGENT_20', 'AGENT', 2000), ('EXAMPLE_MATRIMONY_AGENT_20', 'PLATFORM', 1000), ('EXAMPLE_MATRIMONY_AGENT_20', 'OWNER', 7000),
    ('EXAMPLE_RIDE_COMMISSION', 'MEMBER_CASHBACK', 5000), ('EXAMPLE_RIDE_COMMISSION', 'CUSTOMER_POOL', 500), ('EXAMPLE_RIDE_COMMISSION', 'PLATFORM', 1000),
    ('EXAMPLE_RIDE_COMMISSION', 'OWNER', 3500)
) as l(code, party, bp) on l.code = p.plan_code
where p.tenant_id = :'tenant' and p.scope_level = 'PLAN' and p.plan_version = 1;

-- 4. The packages, each picking its plans.
insert into franchise_package_template (id, tenant_id, name, application_code, description, active, fee_plan_code, commission_plan_code,
                                        referral_plan_code, version, created_at, updated_at)
select gen_random_uuid()::text, :'tenant', t.name, t.app, t.description, true, t.fee, t.commission, null, 0, now(), now()
from (values
    ('EXAMPLE - Matrimony, agent 10%', 'MATRIMONY', 'EXAMPLE to be confirmed by the owner: agent 10%, platform 10%, owner the remainder.',
     'EXAMPLE_MATRIMONY_FEE', 'EXAMPLE_MATRIMONY_AGENT_10'),
    ('EXAMPLE - Matrimony, agent 15%', 'MATRIMONY', 'EXAMPLE to be confirmed by the owner: agent 15%, platform 10%, owner the remainder.',
     'EXAMPLE_MATRIMONY_FEE', 'EXAMPLE_MATRIMONY_AGENT_15'),
    ('EXAMPLE - Matrimony, agent 20%', 'MATRIMONY', 'EXAMPLE to be confirmed by the owner: agent 20%, platform 10%, owner the remainder.',
     'EXAMPLE_MATRIMONY_FEE', 'EXAMPLE_MATRIMONY_AGENT_20'),
    ('EXAMPLE - Ride', 'RIDE', 'EXAMPLE to be confirmed by the owner: cashback 50%, customer pool 5%, platform 10%, owner the remainder.',
     'EXAMPLE_RIDE_FEE', 'EXAMPLE_RIDE_COMMISSION')
) as t(name, app, description, fee, commission);

commit;
