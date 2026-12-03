-- Finds a place by country, type, parent and name (compared without case or extra spaces): the duplicate check made when a place is
-- added, renamed or moved, and for every row of a locations import. It is a plain index, not a unique one, because the reference
-- may already hold the same place twice under two code schemes; the application refuses new duplicates, and a unique index can be
-- added once the existing ones have been merged.
create index idx_location_same_name on location (country_code, type, coalesce(parent_id, ''), lower(btrim(name)));
