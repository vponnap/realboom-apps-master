-- V14: the last subscription answer Rider_FranchiseService gave for each driver (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D11).
-- Before a driver goes online Dispatch asks Franchise whether they need a subscription and whether theirs is active; the answer is
-- kept here for a short while (so a burst of go-online taps is one call) and as the fallback when Franchise cannot be reached: then
-- only a driver whose last known answer let them work may go online. One row per driver; nothing existing is read or changed.
CREATE TABLE IF NOT EXISTS driver_subscription_gate (
    driver_id      VARCHAR(64)  PRIMARY KEY,
    tenant_id      VARCHAR(64)  NOT NULL,
    required       BOOLEAN      NOT NULL,
    active         BOOLEAN      NOT NULL,
    valid_until    TIMESTAMPTZ  NULL,
    blocked_reason VARCHAR(30)  NULL,
    checked_at     TIMESTAMPTZ  NOT NULL
);
