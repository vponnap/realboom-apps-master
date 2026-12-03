-- One row per search a member ran with a premium filter, so a plan's usage can be reported inside the plan's dates - see SearchActivity.
-- No search terms are stored.

CREATE TABLE `search_activities` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `searched_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_search_activities_profile_searched_at` (`profile_id`, `searched_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
