-- Tiers and entitlements of a subscription plan (the MySQL set has the same change as V41). Existing plans keep what every
-- subscription used to grant, so nothing changes for current members.
ALTER TABLE subscription_plans
  ADD COLUMN IF NOT EXISTS tier varchar(16) NULL,
  ADD COLUMN IF NOT EXISTS tagline varchar(160) NULL,
  ADD COLUMN IF NOT EXISTS benefits text NULL,
  ADD COLUMN IF NOT EXISTS contact_views int NOT NULL DEFAULT -1,
  ADD COLUMN IF NOT EXISTS unlimited_interests boolean NOT NULL DEFAULT TRUE,
  ADD COLUMN IF NOT EXISTS premium_search_filters boolean NOT NULL DEFAULT TRUE,
  ADD COLUMN IF NOT EXISTS profile_highlight boolean NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS relationship_manager boolean NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS recommended boolean NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS sort_order int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS list_price numeric(15,2) NULL;
