-- City of the ride being dispatched (the operating-city code of Rider_ConfigService, e.g. HYD). Null for searches
-- started before cities existed and for pickups outside every city: those use the organization/global settings.
-- Read by the dispatch engine to pick the city's radius steps, pickup cap, city-driver restriction, ETA limit and
-- airport-queue switch. Adding a nullable column without a default is a metadata-only change in PostgreSQL.
ALTER TABLE dispatch_search ADD COLUMN IF NOT EXISTS city_code VARCHAR(20) NULL;
