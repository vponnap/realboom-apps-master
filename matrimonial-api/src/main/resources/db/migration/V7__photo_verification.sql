-- Ops-facing photo verification, additive to the existing profile-level review
-- (Profile.reviewStatus) - a photo can be verified independently of whole-profile
-- approval. Does not change any existing visibility/blur gating.

ALTER TABLE `media`
  ADD COLUMN `verified` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `verified_at` datetime(6) NULL,
  ADD COLUMN `verified_by_user_id` varchar(255) NULL;
