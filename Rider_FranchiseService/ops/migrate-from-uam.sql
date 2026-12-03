-- One-off copy of the franchise data from Rider_UAM's database into Rider_FranchiseService's database.
--
--   1. On the UAM database (reads only; nothing in UAM is changed or dropped):
--        psql "$UAM_DB_URL" -v ON_ERROR_STOP=1 -v phase=export -f ops/migrate-from-uam.sql
--      writes six CSV files into the current directory.
--   2. On the franchise database (after the service has started once, so Flyway V1 has created the tables):
--        psql "$FRANCHISE_DB_URL" -v ON_ERROR_STOP=1 -v phase=import -f ops/migrate-from-uam.sql
--      reads the CSV files from the current directory.
--
-- The import is idempotent: every insert is "on conflict do nothing", so running it again, or running it after the
-- service already created a few rows, changes nothing that exists. Franchise ids are preserved (franchise.id is the old
-- org_unit.id), so tokens, matrimonial-api's users.franchise_id and the franchiseIds claim stay valid.
--
-- What is copied: units with unit_type = 'FRANCHISE' (owner, status, code), their applications, the agents with an OPEN
-- placement in the unit (the people who use a place today; employee and assignment become one franchise_member row, the
-- member id is the old employee id), the franchise plans and both role-link tables (OWNER and AGENT). Nothing is copied
-- for the commission tables: they start empty.

\set ON_ERROR_STOP on
select :'phase' = 'export' as run_export, :'phase' = 'import' as run_import \gset

\if :run_export
-- >>> EXPORT
\copy (select u.id, u.tenant_id, u.code, u.owner_user_id, u.status, u.version, u.created_at, u.updated_at from org_unit u where u.unit_type = 'FRANCHISE' and u.owner_user_id is not null order by u.id) to 'franchise.csv' with (format csv, header)
\copy (select fa.id, fa.tenant_id, fa.unit_id as franchise_id, fa.application_code, fa.agent_limit, fa.fee, fa.currency, fa.version, fa.created_at from org_franchise_application fa join org_unit u on u.id = fa.unit_id and u.unit_type = 'FRANCHISE' order by fa.id) to 'franchise_application.csv' with (format csv, header)
\copy (select distinct on (g.employee_id) g.employee_id as id, g.tenant_id, g.unit_id as franchise_id, e.user_id, g.application_code, g.role_code, e.full_name as name, coalesce(e.email, '') as email, e.phone, g.created_at as onboarded_at from org_franchise_agent g join org_employee e on e.id = g.employee_id join org_assignment a on a.employee_id = g.employee_id and a.unit_id = g.unit_id and a.end_date is null join org_unit u on u.id = g.unit_id and u.unit_type = 'FRANCHISE' where e.user_id is not null order by g.employee_id) to 'franchise_member.csv' with (format csv, header)
\copy (select p.id, p.tenant_id, p.application_code, p.country_code, p.country_name, p.state_code, p.state_name, p.city, p.district_code, p.agent_limit, p.fee, p.currency, p.version, p.created_at, p.updated_at from org_franchise_plan p order by p.id) to 'franchise_plan.csv' with (format csv, header)
\copy (select r.tenant_id, 'AGENT' as audience, r.application_code, r.role_code, r.created_at from org_franchise_agent_role r union all select o.tenant_id, 'OWNER', o.application_code, o.role_code, o.created_at from org_franchise_owner_role o order by 1, 2, 3, 4) to 'franchise_agent_role.csv' with (format csv, header)
\copy (select 'org_unit(FRANCHISE)' as source, count(*) as rows from org_unit where unit_type = 'FRANCHISE' and owner_user_id is not null union all select 'org_franchise_application', count(*) from org_franchise_application union all select 'open agent placements', count(*) from org_franchise_agent g join org_assignment a on a.employee_id = g.employee_id and a.unit_id = g.unit_id and a.end_date is null union all select 'org_franchise_plan', count(*) from org_franchise_plan union all select 'role links (agent + owner)', (select count(*) from org_franchise_agent_role) + (select count(*) from org_franchise_owner_role)) to 'expected_counts.csv' with (format csv, header)
-- <<< EXPORT
\endif

\if :run_import
-- >>> IMPORT
begin;

create temp table stg_franchise (id varchar(64), tenant_id varchar(64), code varchar(50), owner_user_id varchar(64), status varchar(20),
                                 version bigint, created_at timestamp(6), updated_at timestamp(6)) on commit drop;
create temp table stg_franchise_application (id varchar(64), tenant_id varchar(64), franchise_id varchar(64), application_code varchar(100),
                                             agent_limit integer, fee numeric(14,2), currency varchar(3), version bigint,
                                             created_at timestamp(6)) on commit drop;
create temp table stg_franchise_member (id varchar(64), tenant_id varchar(64), franchise_id varchar(64), user_id varchar(64),
                                        application_code varchar(100), role_code varchar(100), name varchar(200), email varchar(200),
                                        phone varchar(50), onboarded_at timestamp(6)) on commit drop;
create temp table stg_franchise_plan (id varchar(64), tenant_id varchar(64), application_code varchar(100), country_code varchar(2),
                                      country_name varchar(100), state_code varchar(10), state_name varchar(100), city varchar(100),
                                      district_code varchar(20), agent_limit integer, fee numeric(14,2), currency varchar(3),
                                      version bigint, created_at timestamp(6), updated_at timestamp(6)) on commit drop;
create temp table stg_franchise_agent_role (tenant_id varchar(64), audience varchar(10), application_code varchar(100),
                                            role_code varchar(100), created_at timestamp(6)) on commit drop;

\copy stg_franchise from 'franchise.csv' with (format csv, header)
\copy stg_franchise_application from 'franchise_application.csv' with (format csv, header)
\copy stg_franchise_member from 'franchise_member.csv' with (format csv, header)
\copy stg_franchise_plan from 'franchise_plan.csv' with (format csv, header)
\copy stg_franchise_agent_role from 'franchise_agent_role.csv' with (format csv, header)

-- A unit that is not ACTIVE or SUSPENDED (anything the old structure used for a closed unit) is CLOSED here.
insert into franchise (id, tenant_id, code, owner_user_id, status, version, created_at, updated_at)
select id, tenant_id, code, owner_user_id,
       case when status in ('ACTIVE', 'SUSPENDED') then status else 'CLOSED' end, coalesce(version, 0), created_at, updated_at
from stg_franchise
on conflict do nothing;

insert into franchise_application (id, tenant_id, franchise_id, application_code, agent_limit, fee, currency, version, created_at)
select s.id, s.tenant_id, s.franchise_id, s.application_code, s.agent_limit, s.fee, s.currency, coalesce(s.version, 0), s.created_at
from stg_franchise_application s
where exists (select 1 from franchise f where f.id = s.franchise_id)
on conflict do nothing;

insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, role_code, status, name, email, phone,
                              onboarded_at, version)
select s.id, s.tenant_id, s.franchise_id, s.user_id, 'AGENT', s.application_code, s.role_code, 'ACTIVE', s.name, s.email, s.phone,
       s.onboarded_at, 0
from stg_franchise_member s
where exists (select 1 from franchise f where f.id = s.franchise_id)
on conflict do nothing;

-- Plans point at places (V4): first make the states, districts and typed cities the copied plans name (the same rules as the V4
-- migration; places are shared across organizations and "on conflict do nothing" keeps the ones that exist), then insert the
-- plans with their scope and place.
insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, s.country, 'STATE', s.code, s.name, null, true, 0, 0, localtimestamp, localtimestamp
from (select upper(btrim(country_code)) as country, upper(btrim(state_code)) as code,
             coalesce(nullif(max(btrim(state_name)), ''), upper(btrim(state_code))) as name
      from stg_franchise_plan
      where btrim(coalesce(country_code, '')) <> '' and btrim(coalesce(state_code, '')) <> ''
      group by upper(btrim(country_code)), upper(btrim(state_code))) s
on conflict (country_code, type, code) do nothing;

insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, d.country, 'DISTRICT', d.code, d.name,
       (select st.id from location st where st.country_code = d.country and st.type = 'STATE' and st.code = d.state), true, 0, 0,
       localtimestamp, localtimestamp
from (select upper(btrim(country_code)) as country, upper(btrim(coalesce(state_code, ''))) as state,
             left(case when btrim(coalesce(state_code, '')) = '' then upper(btrim(district_code))
                       else upper(btrim(state_code)) || '-' || upper(btrim(district_code)) end, 40) as code,
             min(btrim(city)) as name
      from stg_franchise_plan
      where btrim(coalesce(country_code, '')) <> '' and btrim(coalesce(district_code, '')) <> ''
      group by upper(btrim(country_code)), upper(btrim(coalesce(state_code, ''))),
               left(case when btrim(coalesce(state_code, '')) = '' then upper(btrim(district_code))
                         else upper(btrim(state_code)) || '-' || upper(btrim(district_code)) end, 40)) d
on conflict (country_code, type, code) do nothing;

insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, c.country, 'CITY', c.code, c.name,
       (select st.id from location st where st.country_code = c.country and st.type = 'STATE' and st.code = c.state), true, 0, 0,
       localtimestamp, localtimestamp
from (select x.country, x.state, x.code, min(x.name) as name
      from (select upper(btrim(country_code)) as country, upper(btrim(coalesce(state_code, ''))) as state, btrim(city) as name,
                   left(case when regexp_replace(regexp_replace(upper(btrim(city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g') <> ''
                             then regexp_replace(regexp_replace(upper(btrim(city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g')
                             else 'X' || substr(md5(lower(btrim(city))), 1, 11) end
                        || case when btrim(coalesce(state_code, '')) = '' then '' else '-' || upper(btrim(state_code)) end, 40) as code
            from stg_franchise_plan
            where btrim(coalesce(country_code, '')) <> '' and btrim(coalesce(city, '')) <> '' and btrim(coalesce(district_code, '')) = '') x
      group by x.country, x.state, x.code) c
on conflict (country_code, type, code) do nothing;

insert into franchise_plan (id, tenant_id, application_code, country_code, country_name, state_code, state_name, city, district_code,
                            agent_limit, fee, currency, plan_scope, location_id, version, created_at, updated_at)
select p.id, p.tenant_id, p.application_code, coalesce(p.country_code, ''), coalesce(p.country_name, ''), coalesce(p.state_code, ''),
       coalesce(p.state_name, ''), coalesce(p.city, ''), coalesce(p.district_code, ''), p.agent_limit, p.fee, p.currency,
       case when btrim(coalesce(p.country_code, '')) = '' then 'GENERAL'
            when btrim(coalesce(p.state_code, '')) = '' and btrim(coalesce(p.city, '')) = '' and btrim(coalesce(p.district_code, '')) = '' then 'COUNTRY'
            else 'PLACE' end,
       case when btrim(coalesce(p.country_code, '')) = '' then null
            when btrim(coalesce(p.district_code, '')) <> '' then
                (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'DISTRICT'
                 and l.code = left(case when btrim(coalesce(p.state_code, '')) = '' then upper(btrim(p.district_code))
                                        else upper(btrim(p.state_code)) || '-' || upper(btrim(p.district_code)) end, 40))
            when btrim(coalesce(p.city, '')) <> '' then
                (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'CITY'
                 and l.code = left(case when regexp_replace(regexp_replace(upper(btrim(p.city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g') <> ''
                                        then regexp_replace(regexp_replace(upper(btrim(p.city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g')
                                        else 'X' || substr(md5(lower(btrim(p.city))), 1, 11) end
                                   || case when btrim(coalesce(p.state_code, '')) = '' then '' else '-' || upper(btrim(p.state_code)) end, 40))
            when btrim(coalesce(p.state_code, '')) <> '' then
                (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'STATE'
                 and l.code = upper(btrim(p.state_code)))
            else null end,
       coalesce(p.version, 0), p.created_at, p.updated_at
from stg_franchise_plan p
on conflict do nothing;

insert into franchise_agent_role (tenant_id, audience, application_code, role_code, created_at)
select tenant_id, audience, application_code, role_code, created_at
from stg_franchise_agent_role
on conflict do nothing;

-- What is in the new tables for the copied franchises; compare with expected_counts.csv written by the export.
select 'franchise' as target, count(*) as rows from franchise
union all select 'franchise_application', count(*) from franchise_application
union all select 'franchise_member (active)', count(*) from franchise_member where status = 'ACTIVE'
union all select 'franchise_plan', count(*) from franchise_plan
union all select 'franchise_agent_role', count(*) from franchise_agent_role;

commit;
-- <<< IMPORT
\endif
