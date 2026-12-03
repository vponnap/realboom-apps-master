-- Whether a new profile skips the ops review queue - see
-- OperationalSettings.autoApproveProfiles. NOT NULL DEFAULT 0 so the existing
-- settings row keeps today's behaviour (review every profile) without a
-- backfill: turning this on is always a deliberate operator decision.
ALTER TABLE `operational_settings`
  ADD COLUMN `auto_approve_profiles` bit(1) NOT NULL DEFAULT b'0';
