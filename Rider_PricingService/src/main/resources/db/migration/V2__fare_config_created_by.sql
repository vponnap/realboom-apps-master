-- Audit column for fare configs created through the internal admin API
-- (/api/v1/internal/admin/fare-configs) — records which admin user created the config.
-- Nullable: pre-existing rows and configs created via /api/v1/pricing/fare-configs have none.
ALTER TABLE fare_configs ADD COLUMN created_by VARCHAR(255);
