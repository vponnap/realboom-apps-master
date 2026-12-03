-- "Who viewed my profile" - one row per viewer->viewed pair, upserted (viewed_at
-- refreshed) on every view rather than an unbounded per-view event log.

CREATE TABLE `profile_views` (
  `id` varchar(255) NOT NULL,
  `viewer_profile_id` varchar(255) NOT NULL,
  `viewed_profile_id` varchar(255) NOT NULL,
  `viewed_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_profile_views_pair` (`viewer_profile_id`, `viewed_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
