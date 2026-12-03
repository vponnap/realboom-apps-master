-- V7: organizations (tenants).
-- Operational records (bookings, cancellations, saved passengers, linked IRCTC accounts, report jobs) carry the
-- organization they were created in. NULL for every existing row (stored before organizations): such a row stays
-- visible to every caller until it is backfilled, e.g.  UPDATE train_bookings SET tenant_id = '<org id>' WHERE tenant_id IS NULL;
-- Class commission rates are configuration: NULL = the rate shared by every organization, a value = that
-- organization's own rate, which wins over the shared one for it.
ALTER TABLE train_bookings ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE train_cancellations ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE travel_users ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE irctc_accounts ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE report_jobs ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE train_class_commissions ADD COLUMN IF NOT EXISTS tenant_id varchar(64);

-- One rate per class and organization, and one among the shared rates.
ALTER TABLE train_class_commissions DROP CONSTRAINT IF EXISTS uk_train_class_commissions_class_code;
CREATE UNIQUE INDEX IF NOT EXISTS uk_train_class_commissions_class_shared
    ON train_class_commissions (class_code) WHERE tenant_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_train_class_commissions_class_tenant
    ON train_class_commissions (class_code, tenant_id) WHERE tenant_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_train_bookings_tenant ON train_bookings (tenant_id);
CREATE INDEX IF NOT EXISTS ix_train_cancellations_tenant ON train_cancellations (tenant_id);
CREATE INDEX IF NOT EXISTS ix_travel_users_tenant ON travel_users (tenant_id);
CREATE INDEX IF NOT EXISTS ix_irctc_accounts_tenant ON irctc_accounts (tenant_id);
CREATE INDEX IF NOT EXISTS ix_report_jobs_tenant ON report_jobs (tenant_id);
