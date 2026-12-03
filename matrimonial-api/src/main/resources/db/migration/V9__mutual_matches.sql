-- MutualMatch is the authoritative "these two profiles are a match" record, separate
-- from Interest's ACCEPTED status - see MutualMatchService. Backfilled at startup for
-- interests already ACCEPTED before this table existed (MutualMatchBackfillRunner).

CREATE TABLE `mutual_matches` (
  `id` varchar(255) NOT NULL,
  `profile_a_id` varchar(255) NOT NULL,
  `profile_b_id` varchar(255) NOT NULL,
  `origin_interest_id` varchar(255) NULL,
  `status` varchar(20) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `unmatched_at` datetime(6) NULL,
  `unmatched_by_profile_id` varchar(255) NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_mutual_matches_profile_pair` (`profile_a_id`, `profile_b_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
