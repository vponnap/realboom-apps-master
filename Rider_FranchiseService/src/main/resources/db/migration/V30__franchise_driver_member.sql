-- Drivers become franchise members (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D1): a franchise_member row with
-- member_type = 'DRIVER' for the application BESTRIDE_RIDER_APP. A driver with no such row is company-run.
-- A driver never uses an agent place: the agent counts, lists and checks of the service read member_type = 'AGENT' only.

-- A driver may have no email. Agents still need one: the service keeps validating it when an agent is added.
alter table franchise_member alter column email drop not null;

-- One open place per email, franchise and application is an agent rule (V2): drivers are not limited by email.
drop index uk_franchise_member_open_email;
create unique index uk_franchise_member_open_email on franchise_member (franchise_id, application_code, lower(email))
    where status in ('ACTIVE', 'PENDING') and member_type = 'AGENT';

-- One open row per person, franchise, application and kind of member (replaces V10's index, which had no member_type): the same
-- person may be an agent and a driver of one franchise. A REMOVED row stays history and never blocks a new one.
drop index uk_franchise_member_open_user;
create unique index uk_franchise_member_open_user on franchise_member (franchise_id, application_code, user_id, member_type)
    where status in ('ACTIVE', 'PENDING');

-- "Which franchise does this driver ride for" and the per-kind lookups of one person.
create index idx_franchise_member_user_type on franchise_member (tenant_id, user_id, member_type);

-- A driver rides for at most one franchise of an organization at a time; two parallel adds cannot both succeed.
create unique index uk_franchise_member_active_driver on franchise_member (tenant_id, user_id)
    where member_type = 'DRIVER' and status = 'ACTIVE';
