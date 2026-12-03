-- The place a franchise covers for an application. Nullable: franchises opened before places existed keep working with none.
-- Only one ACTIVE franchise of an organization may hold a place for an application; that rule depends on the franchise's status
-- (a closed or suspended franchise releases the place), which a unique index cannot see, so the service enforces it under a lock
-- on the location row (FranchiseStore.holderOfPlaceForUpdate) and this index makes the check cheap.
alter table franchise_application add column location_id varchar(64);
alter table franchise_application add constraint fk_franchise_application_location foreign key (location_id) references location (id);
create index idx_franchise_application_place on franchise_application (tenant_id, application_code, location_id) where location_id is not null;
