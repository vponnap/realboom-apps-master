-- Franchise plans by place.
--
-- 1. `location`: the shared (platform-wide) reference of places. It has NO tenant_id on purpose: every organization's plans point at the
--    same rows, and only the plans are organization data.
-- 2. `franchise_plan` gets a scope and links to a place (location_id) or, for a type default, a place type under a place or a country.
-- 3. Data: the places named by the existing plans are created (state, district, typed city) and the plans linked to them. The old
--    columns (country_code, state_code, city, district_code, ...) are kept and stay filled for the old API fields.
-- Nothing is dropped except the old unique key, which the three narrower unique indexes below replace.

create table location (
    id           varchar(64)  primary key,
    country_code varchar(2)   not null,
    type         varchar(20)  not null,
    code         varchar(40)  not null,
    name         varchar(200) not null,
    parent_id    varchar(64),
    active       boolean      not null default true,
    sort_order   integer      not null default 0,
    version      bigint       not null default 0,
    created_at   timestamp(6) not null,
    updated_at   timestamp(6) not null,
    constraint uk_location_key unique (country_code, type, code),
    constraint fk_location_parent foreign key (parent_id) references location (id),
    constraint ck_location_type check (type in ('STATE', 'DISTRICT', 'CITY', 'MUNICIPALITY', 'TOWN', 'MANDAL', 'WARD', 'VILLAGE')),
    constraint ck_location_not_own_parent check (parent_id is null or parent_id <> id)
);
create index idx_location_parent on location (parent_id, sort_order, name, id);
create index idx_location_browse on location (country_code, type, active, name, id);

alter table franchise_plan add column plan_scope        varchar(20) not null default 'GENERAL';
alter table franchise_plan add column location_id       varchar(64);
alter table franchise_plan add column scope_type        varchar(20);
alter table franchise_plan add column scope_location_id varchar(64);
alter table franchise_plan add constraint fk_franchise_plan_location foreign key (location_id) references location (id);
alter table franchise_plan add constraint fk_franchise_plan_scope_location foreign key (scope_location_id) references location (id);

-- ---- Data: places from the existing plans -------------------------------------------------------------------------------------

-- States (one per country and state code).
insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, s.country, 'STATE', s.code, s.name, null, true, 0, 0, localtimestamp, localtimestamp
from (select upper(btrim(country_code)) as country, upper(btrim(state_code)) as code,
             coalesce(nullif(max(btrim(state_name)), ''), upper(btrim(state_code))) as name
      from franchise_plan
      where btrim(country_code) <> '' and btrim(state_code) <> ''
      group by upper(btrim(country_code)), upper(btrim(state_code))) s
on conflict (country_code, type, code) do nothing;

-- Districts: a first-release district plan has the district's name in `city` and its code in `district_code`.
insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, d.country, 'DISTRICT', d.code, d.name,
       (select st.id from location st where st.country_code = d.country and st.type = 'STATE' and st.code = d.state), true, 0, 0,
       localtimestamp, localtimestamp
from (select upper(btrim(country_code)) as country, upper(btrim(state_code)) as state,
             left(case when btrim(state_code) = '' then upper(btrim(district_code))
                       else upper(btrim(state_code)) || '-' || upper(btrim(district_code)) end, 40) as code,
             min(btrim(city)) as name
      from franchise_plan
      where btrim(country_code) <> '' and btrim(district_code) <> ''
      group by upper(btrim(country_code)), upper(btrim(state_code)),
               left(case when btrim(state_code) = '' then upper(btrim(district_code))
                         else upper(btrim(state_code)) || '-' || upper(btrim(district_code)) end, 40)) d
on conflict (country_code, type, code) do nothing;

-- Typed cities (no district code): a CITY under its state; the code is the name in capitals, then the state code.
insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
select gen_random_uuid()::text, c.country, 'CITY', c.code, c.name,
       (select st.id from location st where st.country_code = c.country and st.type = 'STATE' and st.code = c.state), true, 0, 0,
       localtimestamp, localtimestamp
from (select x.country, x.state, x.code, min(x.name) as name
      from (select upper(btrim(country_code)) as country, upper(btrim(state_code)) as state, btrim(city) as name,
                   left(case when regexp_replace(regexp_replace(upper(btrim(city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g') <> ''
                             then regexp_replace(regexp_replace(upper(btrim(city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g')
                             else 'X' || substr(md5(lower(btrim(city))), 1, 11) end
                        || case when btrim(state_code) = '' then '' else '-' || upper(btrim(state_code)) end, 40) as code
            from franchise_plan
            where btrim(country_code) <> '' and btrim(city) <> '' and btrim(district_code) = '') x
      group by x.country, x.state, x.code) c
on conflict (country_code, type, code) do nothing;

-- Link the plans.
update franchise_plan p set plan_scope = 'PLACE',
    location_id = (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'DISTRICT'
                   and l.code = left(case when btrim(p.state_code) = '' then upper(btrim(p.district_code))
                                          else upper(btrim(p.state_code)) || '-' || upper(btrim(p.district_code)) end, 40))
where btrim(p.country_code) <> '' and btrim(p.district_code) <> '';

update franchise_plan p set plan_scope = 'PLACE',
    location_id = (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'CITY'
                   and l.code = left(case when regexp_replace(regexp_replace(upper(btrim(p.city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g') <> ''
                                          then regexp_replace(regexp_replace(upper(btrim(p.city)), '[^A-Z0-9]+', '-', 'g'), '^-+|-+$', '', 'g')
                                          else 'X' || substr(md5(lower(btrim(p.city))), 1, 11) end
                                     || case when btrim(p.state_code) = '' then '' else '-' || upper(btrim(p.state_code)) end, 40))
where btrim(p.country_code) <> '' and btrim(p.city) <> '' and btrim(p.district_code) = '';

update franchise_plan p set plan_scope = 'PLACE',
    location_id = (select l.id from location l where l.country_code = upper(btrim(p.country_code)) and l.type = 'STATE'
                   and l.code = upper(btrim(p.state_code)))
where btrim(p.country_code) <> '' and btrim(p.state_code) <> '' and btrim(p.city) = '' and btrim(p.district_code) = '';

update franchise_plan set plan_scope = 'COUNTRY'
where btrim(country_code) <> '' and btrim(state_code) = '' and btrim(city) = '' and btrim(district_code) = '';

-- ---- Constraints ---------------------------------------------------------------------------------------------------------------

alter table franchise_plan drop constraint uk_franchise_plan;
alter table franchise_plan add constraint ck_franchise_plan_scope check (plan_scope in ('GENERAL', 'COUNTRY', 'PLACE', 'TYPE_DEFAULT'));
alter table franchise_plan add constraint ck_franchise_plan_place check ((plan_scope = 'PLACE') = (location_id is not null));
alter table franchise_plan add constraint ck_franchise_plan_type_default
    check (plan_scope <> 'TYPE_DEFAULT' or (scope_type is not null and country_code <> ''));

-- One own plan per place per application per organization.
create unique index uk_franchise_plan_place on franchise_plan (tenant_id, application_code, location_id) where plan_scope = 'PLACE';
-- One type default per application, type and parent place (or country).
create unique index uk_franchise_plan_type_default on franchise_plan
    (tenant_id, application_code, country_code, coalesce(scope_location_id, ''), scope_type) where plan_scope = 'TYPE_DEFAULT';
-- One general plan, and one plan per country, per application.
create unique index uk_franchise_plan_country on franchise_plan (tenant_id, application_code, country_code)
    where plan_scope in ('GENERAL', 'COUNTRY');
create index idx_franchise_plan_location on franchise_plan (location_id);
create index idx_franchise_plan_scope_location on franchise_plan (scope_location_id);
