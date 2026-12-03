-- OPTIONAL EXAMPLE, not run by the service and not a migration. A fresh environment has NO fee, commission plan, referral plan or
-- payout rule: an administrator adds them in the Franchise money rules screens (or through the API, docs/FRANCHISE_CORE_API.md).
-- This file loads the defaults of docs/FRANCHISE_MODEL_SPEC.md as one starting point for a test environment.
-- The figures are the spec's examples and still need the legal and tax sign-off of spec section 10; change them before loading.
--
-- Usage (one organization, platform-wide rules, all from today on):
--   psql "$FRANCHISE_DB_URL" -v ON_ERROR_STOP=1 -v tenant=default -v from=2026-11-01 -f ops/example-money-rules.sql
-- Safe to run once per organization and start day: it stops with an error on the unique keys if the same version already exists.
-- Rows are written exactly as the API would (version 1 of the platform / vertical scope, lock version 0).

begin;

-- Franchise fee: Rs 1,00,000 per vertical, GST included at 18% (1800 bp), up to 20 agents.
insert into franchise_fee_schedule (id, tenant_id, scope_level, franchise_id, city_code, vertical, fee_type, fee_amount, gst_treatment, gst_rate_bp,
                                    currency, max_agents, rule_version, effective_from, version, created_at, updated_at)
values (gen_random_uuid()::text, :'tenant', 'PLATFORM', '', '', '', 'FIXED', 100000.00, 'INCLUSIVE', 1800, 'INR', 20, 1, :'from', 0, now(), now());

-- Ride and food: Rs 100 per day incl. 18% GST. Cashback 50%, customer pool 5%, platform 10%, owner the remainder (35%).
insert into commission_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_version, effective_from, gst_rate_bp, gst_treatment,
                             rounding_mode, remainder_party, cashback_condition, unearned_cashback_party, version, created_at, updated_at)
select gen_random_uuid()::text, :'tenant', 'VERTICAL', '', '', v, 1, :'from', 1800, 'INCLUSIVE', 'HALF_UP', 'OWNER', 'ALWAYS', 'PLATFORM', 0, now(), now()
from (values ('RIDE'), ('FOOD')) as verticals(v);

insert into commission_plan_line (plan_id, tenant_id, party, basis_points, value_type, active)
select p.id, :'tenant', l.party, l.bp, 'PERCENTAGE', true
from commission_plan p
cross join (values ('MEMBER_CASHBACK', 5000), ('CUSTOMER_POOL', 500), ('PLATFORM', 1000), ('REFERRER', 0), ('OWNER', 3500)) as l(party, bp)
where p.tenant_id = :'tenant' and p.scope_level = 'VERTICAL' and p.vertical in ('RIDE', 'FOOD') and p.plan_version = 1;

-- Matrimony: success fee shared agent 15% (inside the 10-20% default bounds), platform 10%, owner the remainder (75%). No GST split here: set the
-- treatment the CA confirms (spec section 11, item 6) before real use.
insert into commission_plan (id, tenant_id, scope_level, franchise_id, city_code, vertical, plan_version, effective_from, gst_rate_bp, gst_treatment,
                             rounding_mode, remainder_party, cashback_condition, unearned_cashback_party, agent_min_bp, agent_max_bp, version, created_at, updated_at)
values (gen_random_uuid()::text, :'tenant', 'VERTICAL', '', '', 'MATRIMONY', 1, :'from', null, 'NOT_APPLICABLE', 'HALF_UP', 'OWNER', 'ALWAYS', 'PLATFORM',
        1000, 2000, 0, now(), now());

insert into commission_plan_line (plan_id, tenant_id, party, basis_points, value_type, active)
select p.id, :'tenant', l.party, l.bp, 'PERCENTAGE', true
from commission_plan p
cross join (values ('AGENT', 1500), ('PLATFORM', 1000), ('REFERRER', 0), ('OWNER', 7500)) as l(party, bp)
where p.tenant_id = :'tenant' and p.scope_level = 'VERTICAL' and p.vertical = 'MATRIMONY' and p.plan_version = 1;

-- Referral: nothing (spec default 0 bp). Add a referral plan row to switch it on.

-- Payout: no minimum and no fee unless you add a payout rule; example (commented out): minimum Rs 100, 2% fee plus 18% GST on the fee.
-- insert into payout_rule (id, tenant_id, scope_level, franchise_id, city_code, vertical, minimum_amount, fee_type, fee_percentage_bp, percentage_base,
--                          gst_treatment, gst_rate_bp, currency, rule_version, effective_from, version, created_at, updated_at)
-- values (gen_random_uuid()::text, :'tenant', 'PLATFORM', '', '', '', 100.00, 'PERCENTAGE', 200, 'PAYOUT_AMOUNT', 'EXCLUSIVE', 1800, 'INR', 1, :'from', 0, now(), now());

commit;
