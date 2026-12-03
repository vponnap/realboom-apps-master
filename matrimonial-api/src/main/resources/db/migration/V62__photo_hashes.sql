-- Perceptual hashes of profile photos, to warn when the same picture is on two profiles. The hash is split into four 16-bit bands so
-- near-identical pictures are found by an indexed lookup on any band. Additive only; photos uploaded before this are not hashed.
CREATE TABLE `photo_hashes` (
  `id` varchar(255) NOT NULL,
  `tenant_id` varchar(64) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `photo_id` varchar(255) NOT NULL,
  `hash` bigint NOT NULL,
  `band0` int NOT NULL,
  `band1` int NOT NULL,
  `band2` int NOT NULL,
  `band3` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UX_photo_hashes_photo` (`photo_id`),
  KEY `IX_photo_hashes_b0` (`tenant_id`, `band0`),
  KEY `IX_photo_hashes_b1` (`tenant_id`, `band1`),
  KEY `IX_photo_hashes_b2` (`tenant_id`, `band2`),
  KEY `IX_photo_hashes_b3` (`tenant_id`, `band3`),
  KEY `IX_photo_hashes_profile` (`profile_id`)
);
