-- Pre-computed daily numbers for the admin dashboard, so a 30 or 90 day chart is one indexed range read instead of
-- loading every booking of the period. Rebuilt from train_bookings by the rollup job (see TrainDashboardRollupService):
-- the table is a cache of what the bookings say, never a source of truth, and can be emptied and rebuilt at any time.
--
-- tenant_key is the booking's organization, or '' for a booking stored before organizations (visible to every caller, like
-- the bookings themselves). stat_day is a calendar day in the service's configured zone (railcab.train.admin.zone).
CREATE TABLE IF NOT EXISTS train_daily_stats (
    tenant_key  varchar(64)   NOT NULL DEFAULT '',
    stat_day    date          NOT NULL,
    bookings    bigint        NOT NULL DEFAULT 0,
    revenue     numeric(16,2) NOT NULL DEFAULT 0,
    computed_at timestamptz   NOT NULL,
    PRIMARY KEY (tenant_key, stat_day)
);
CREATE INDEX IF NOT EXISTS idx_train_daily_stats_day ON train_daily_stats (stat_day);
