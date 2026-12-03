-- The offer sweep takes OFFERED rows in a recent created_at window every few seconds, which no index covered.
-- The per-ride lookups of the same sweep are served by idx_driver_ride_request_events_ride_driver (V3).
--
-- Built CONCURRENTLY so writes to the table carry on during the build. Flyway (10.x, flyway-database-postgresql)
-- recognises CREATE INDEX CONCURRENTLY and runs this script outside a transaction, which is why it holds this one
-- statement only: do not add other statements to this file. It needs spring.flyway.postgresql.transactional-lock=false
-- (set in application.properties): with the default transaction-scoped Flyway lock the build waits forever on
-- Flyway's own open transaction. If a build fails it leaves an INVALID index of this name, which IF NOT EXISTS would
-- accept: drop it before migrating again.
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_drre_type_created ON driver_ride_request_events (event_type, created_at);
