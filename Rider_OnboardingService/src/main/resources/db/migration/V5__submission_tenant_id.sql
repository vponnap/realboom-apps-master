-- The organization a submission belongs to. Null for submissions stored before organizations; those stay visible to
-- everyone until they are backfilled. Form schemas and onboarding types stay global.
ALTER TABLE onboarding_submissions ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_onboarding_submissions_tenant ON onboarding_submissions(tenant_id);
