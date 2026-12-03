-- Pre-computed daily ledger activity for the admin dashboard: how many journals of each type were posted on a calendar day and
-- what they were worth, so a 30 or 90 day chart is one indexed range read instead of scanning the journal table.
-- A cache of the journal table, never a source of truth: it is rebuilt from the journals (the ledger is append-only, so a past day
-- does not change) and can be emptied and rebuilt at any time. It holds no balances and never feeds a posting.
--
-- Every computed (tenant, day) also has a row with journal_type '*' holding the day's totals; its presence says "this day has been
-- computed" (a day with no journals still has it, with zero), which is how a reader tells a quiet day from a day not yet computed.
CREATE TABLE wallet_daily_stats (
    tenant_id    VARCHAR(64)   NOT NULL,
    stat_day     DATE          NOT NULL,
    journal_type VARCHAR(32)   NOT NULL,
    journals     BIGINT        NOT NULL DEFAULT 0,
    amount       NUMERIC(18,2) NOT NULL DEFAULT 0,
    computed_at  TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (tenant_id, stat_day, journal_type)
);
CREATE INDEX idx_wallet_daily_stats_day ON wallet_daily_stats (stat_day);
