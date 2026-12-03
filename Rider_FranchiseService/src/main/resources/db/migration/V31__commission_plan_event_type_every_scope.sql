-- Commission plans per event type at every scope (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D10): a franchise, a named plan, a city
-- and a place type may now each have a plan for one kind of event next to their plan for every event, so one franchise can have a ride
-- plan (RIDE_COMPLETED) and a driver subscription plan (DRIVER_SUBSCRIPTION) side by side. RuleScope.precedence keeps the order of the
-- levels; at each level the row for the posting's event type wins over the row without one. EVENT_TYPE_VERTICAL stays the vertical's
-- event plan; VERTICAL and PLATFORM rows never carry an event type, and an event type always needs a vertical. Existing rows all keep
-- their event type (empty everywhere but EVENT_TYPE_VERTICAL), so nothing in force changes. The unique key and the scope index already
-- contain event_type (V21).
alter table commission_plan drop constraint ck_commission_plan_event_type;
alter table commission_plan add constraint ck_commission_plan_event_type
    check ((scope_level = 'EVENT_TYPE_VERTICAL' and event_type <> '' and vertical <> '' and franchise_id = '' and city_code = ''
            and place_type = '' and country_code = '' and plan_code = '')
        or (scope_level in ('FRANCHISE', 'PLAN', 'CITY_VERTICAL', 'PLACE_TYPE_VERTICAL') and (event_type = '' or vertical <> ''))
        or (scope_level in ('VERTICAL', 'PLATFORM') and event_type = ''));

-- The driver subscription (D8) is an event of the ride app, split between the driver's franchise owner and the platform. It is not routed
-- by place. Added to the shared catalog only when no shared row has the code yet, so a repeat or an earlier manual insert is harmless.
insert into event_type (id, tenant_id, code, application_code, description, location_based, active)
select 'shared-DRIVER_SUBSCRIPTION', null, 'DRIVER_SUBSCRIPTION', 'BESTRIDE_RIDER_APP', 'A driver subscription charged', false, true
where not exists (select 1 from event_type where tenant_id is null and code = 'DRIVER_SUBSCRIPTION');
