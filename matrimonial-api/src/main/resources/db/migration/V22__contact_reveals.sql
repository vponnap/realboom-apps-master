-- Records a spent CONTACT_REVEAL credit per viewer-target pair, so a subsequent view of the
-- same target doesn't re-charge - see ContactReveal.

CREATE TABLE `contact_reveals` (
  `id` varchar(255) NOT NULL,
  `viewer_profile_id` varchar(255) NOT NULL,
  `viewed_profile_id` varchar(255) NOT NULL,
  `revealed_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_contact_reveals_viewer_viewed` (`viewer_profile_id`, `viewed_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
