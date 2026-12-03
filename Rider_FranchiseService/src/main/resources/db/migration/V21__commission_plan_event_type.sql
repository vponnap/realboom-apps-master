-- Commission plans per event type: a plan may be set for one kind of event (for example a booking or a membership sale) of a vertical.
-- It is a new scope level, EVENT_TYPE_VERTICAL, that sits between PLACE_TYPE_VERTICAL and VERTICAL when plans are resolved (see
-- RuleScope.precedence), so a franchise's own plan, a linked named plan, a city plan and a place-type plan still come first. Every
-- existing plan keeps event_type empty, so nothing changes for them. event_type is the event type the posting carries (upper case,
-- digits and underscores) and is not constrained to a list here, so a new event type needs no migration.
alter table commission_plan add column event_type varchar(60) not null default '';

alter table commission_plan drop constraint ck_commission_plan_scope;
alter table commission_plan add constraint ck_commission_plan_scope
    check (scope_level in ('FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL', 'EVENT_TYPE_VERTICAL', 'VERTICAL', 'PLATFORM'));
-- An event type belongs to the event-type level alone, and that level needs an event type and a vertical and nothing else.
alter table commission_plan add constraint ck_commission_plan_event_type
    check ((scope_level = 'EVENT_TYPE_VERTICAL' and event_type <> '' and vertical <> '' and franchise_id = '' and city_code = ''
            and place_type = '' and country_code = '' and plan_code = '')
        or (scope_level <> 'EVENT_TYPE_VERTICAL' and event_type = ''));

alter table commission_plan drop constraint uk_commission_plan;
alter table commission_plan add constraint uk_commission_plan
    unique (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, event_type, plan_version);
drop index idx_commission_plan_scope;
create index idx_commission_plan_scope
    on commission_plan (tenant_id, scope_level, franchise_id, city_code, vertical, place_type, country_code, plan_code, event_type, effective_from);
