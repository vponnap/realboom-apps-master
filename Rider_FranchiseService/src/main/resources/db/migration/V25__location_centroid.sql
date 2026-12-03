-- Where a place is, for finding the place of a map point (GET /internal/places/locate, docs/FRANCHISE_PLAN.md step 3).
--
-- `location` has no boundaries (no PostGIS, no polygons), so each place may carry an approximate centre and a radius in metres.
-- The locate rule is an approximation: a point is "in" a place when it is within the place's radius of its centre (or within
-- the default radius of its type when none is stored, see PlaceGeometry). Places stay shared reference data (no tenant_id):
-- only which franchise holds a place is organization data, and that lookup keeps its own tenant filter.
-- Nullable and additive: places without a centre keep working exactly as before, they are simply never matched by a point.
alter table location add column centroid_lat numeric(9, 6);
alter table location add column centroid_lng numeric(9, 6);
alter table location add column radius_m     integer;

alter table location add constraint ck_location_centroid_pair
    check ((centroid_lat is null) = (centroid_lng is null));
alter table location add constraint ck_location_centroid_range
    check (centroid_lat is null or (centroid_lat between -90 and 90 and centroid_lng between -180 and 180));
alter table location add constraint ck_location_radius
    check (radius_m is null or (radius_m > 0 and radius_m <= 1000000 and centroid_lat is not null));

-- The locate query first narrows by latitude; places without a centre are not indexed.
create index idx_location_centroid on location (centroid_lat, centroid_lng) where centroid_lat is not null;
