-- Commission plans per place type: a plan may be set for one type of place (state, district, city ...) of an application, optionally
-- within one country. It is a new scope level, PLACE_TYPE_VERTICAL, that sits between CITY_VERTICAL and VERTICAL when plans are
-- resolved (see RuleScope.precedence). Every existing plan keeps both new columns empty, so nothing changes for them.
-- place_type is not constrained to a list here: the allowed types are the LocationType enum, checked by the service, so a new place
-- type needs no migration. Blank parts are empty strings (as in the other scope columns) so one scope has exactly one spelling.
alter table commission_plan add column place_type varchar(20) not null default '';
alter table commission_plan add column country_code varchar(2) not null default '';

alter table commission_plan drop constraint ck_commission_plan_scope;
alter table commission_plan add constraint ck_commission_plan_scope
    check (scope_level in ('FRANCHISE', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL', 'VERTICAL', 'PLATFORM'));
-- A place type (and country) belongs to the place-type level alone, and that level needs a place type and a vertical.
alter table commission_plan add constraint ck_commission_plan_place_type
    check ((scope_level = 'PLACE_TYPE_VERTICAL' and place_type <> '' and vertical <> '' and franchise_id = '' and city_code = '')
        or (scope_level <> 'PLACE_TYPE_VERTICAL' and place_type = '' and country_code = ''));

-- Versions are counted per scope, and the scope now includes the place type and country (per organization, as before).
alter table commission_plan drop constraint uk_commission_plan;
alter table commission_plan add constraint uk_commission_plan
    unique (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_version);
drop index idx_commission_plan_scope;
create index idx_commission_plan_scope
    on commission_plan (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, effective_from);
