-- A pincode (postal code area) becomes a place type: the finest place a franchise can cover. It sits under a ward, village, mandal, city,
-- municipality, town or district. Existing places and packages are unchanged.
alter table location drop constraint ck_location_type;
alter table location add constraint ck_location_type
    check (type in ('STATE', 'DISTRICT', 'CITY', 'MUNICIPALITY', 'TOWN', 'MANDAL', 'WARD', 'VILLAGE', 'PINCODE'));

alter table franchise_package_template drop constraint ck_package_template_place_type;
alter table franchise_package_template add constraint ck_package_template_place_type
    check (place_type is null or place_type in ('STATE', 'DISTRICT', 'CITY', 'MUNICIPALITY', 'TOWN', 'MANDAL', 'WARD', 'VILLAGE', 'PINCODE'));
