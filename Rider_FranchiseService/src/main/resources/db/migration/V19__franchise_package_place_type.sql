-- A package can be for one TYPE of place (state, district, city, ...). A franchise opened from such a package must cover a place of
-- that type, and takes its agent places and fee from the franchise plan ("Fees by place type") that applies to that place, unless the
-- request or the package's named fee plan says otherwise. Blank: the package is for any place and keeps its own agent places.
-- The values are the names of the LocationType enum. Existing packages stay as they are (blank).
alter table franchise_package_template add column place_type varchar(30);
alter table franchise_package_template add constraint ck_package_template_place_type
    check (place_type is null or place_type in ('STATE', 'DISTRICT', 'CITY', 'MUNICIPALITY', 'TOWN', 'MANDAL', 'WARD', 'VILLAGE'));
