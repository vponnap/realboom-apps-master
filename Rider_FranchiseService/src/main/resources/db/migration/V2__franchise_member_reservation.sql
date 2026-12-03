-- A place is reserved (PENDING, with an expiry) before the agent's login is made in Rider_UAM, then confirmed ACTIVE.
-- A PENDING member counts against the franchise's limit only until reserved_until; it is never shown as an agent.
alter table franchise_member add column reserved_until timestamp(6);
alter table franchise_member drop constraint ck_franchise_member_status;
alter table franchise_member add constraint ck_franchise_member_status check (status in ('ACTIVE', 'REMOVED', 'PENDING'));
alter table franchise_member add constraint ck_franchise_member_reservation
    check ((status = 'PENDING') = (reserved_until is not null));

-- One open place per email, franchise and application: two parallel adds of the same new email cannot both reserve it.
create unique index uk_franchise_member_open_email on franchise_member (franchise_id, application_code, lower(email))
    where status in ('ACTIVE', 'PENDING');
create index idx_franchise_member_pending on franchise_member (reserved_until) where status = 'PENDING';
