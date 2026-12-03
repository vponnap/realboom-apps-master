-- A removed agent can be placed again: the one-row-per-person rule applies to open places only (ACTIVE, PENDING), as the
-- one-open-place-per-email rule from V2 already does. A REMOVED row is history and never blocks a new placement.
alter table franchise_member drop constraint uk_franchise_member;
create unique index uk_franchise_member_open_user on franchise_member (franchise_id, application_code, user_id)
    where status in ('ACTIVE', 'PENDING');
