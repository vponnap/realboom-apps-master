-- Stored daily ride numbers behind the admin dashboard rides-trend chart. A cache of ride_requests: it holds no fact of its own,
-- is rebuilt from the rides by the scheduled job (never adjusted by a counter) and can be emptied at any time.
-- tenant_key is the ride's organization, empty for rides that belong to none. stat_day is the calendar day in the legacy business
-- zone (the zone ride_requests.created_at is written in).
CREATE TABLE IF NOT EXISTS ride_daily_stats (
    tenant_key  VARCHAR(64)   NOT NULL DEFAULT '',
    stat_day    DATE          NOT NULL,
    requested   BIGINT        NOT NULL DEFAULT 0,
    completed   BIGINT        NOT NULL DEFAULT 0,
    cancelled   BIGINT        NOT NULL DEFAULT 0,
    revenue     NUMERIC(18,2) NOT NULL DEFAULT 0,
    computed_at TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_key, stat_day)
);

CREATE INDEX IF NOT EXISTS idx_ride_daily_stats_day ON ride_daily_stats (stat_day);
