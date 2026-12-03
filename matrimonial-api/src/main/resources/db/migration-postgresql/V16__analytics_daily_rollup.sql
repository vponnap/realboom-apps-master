-- Precomputed per-day numbers behind the ops time-series analytics (AnalyticsRangeService.timeSeries).
-- Rebuilt from the source tables by the daily rollup job; never written by request paths.
--
-- One row per (UTC day, tenant, franchise, metric). tenant_id / franchise_key are never NULL:
--   tenant_id     the owner's trimmed tenant ('' = no tenant); '~everyone' = rows that only the unrestricted view counts
--                 (messages, and rows whose owner no longer exists)
--   franchise_key the owner's franchise id; '~none' = no franchise
CREATE TABLE matrimony_daily_stats (
  stat_day      date          NOT NULL,
  tenant_id     varchar(64)   NOT NULL,
  franchise_key varchar(64)   NOT NULL,
  metric        varchar(40)   NOT NULL,
  value         numeric(19,2) NOT NULL,
  PRIMARY KEY (stat_day, tenant_id, franchise_key, metric)
);

-- A day is only served from the rollup when it has a marker: "computed, all zeros" (no stat rows) is
-- different from "not computed yet". A day is computed for every tenant and franchise at once.
CREATE TABLE matrimony_daily_stat_days (
  stat_day    date        NOT NULL PRIMARY KEY,
  computed_at timestamptz NOT NULL
);
