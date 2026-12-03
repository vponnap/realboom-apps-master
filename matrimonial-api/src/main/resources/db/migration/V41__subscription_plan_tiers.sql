-- Tiers and entitlements of a subscription plan. Plans that exist already keep what every subscription used to grant
-- (unlimited interests, free contact reveals, the advanced filters), so nothing changes for current members.
ALTER TABLE subscription_plans
  ADD COLUMN tier VARCHAR(16) NULL,
  ADD COLUMN tagline VARCHAR(160) NULL,
  ADD COLUMN benefits TEXT NULL,
  ADD COLUMN contact_views INT NOT NULL DEFAULT -1,
  ADD COLUMN unlimited_interests BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN premium_search_filters BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN profile_highlight BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN relationship_manager BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN recommended BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN sort_order INT NOT NULL DEFAULT 0,
  ADD COLUMN list_price DECIMAL(15,2) NULL;
