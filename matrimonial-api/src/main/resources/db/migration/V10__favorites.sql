-- Favorite/shortlist: a private "save for later" bookmark, distinct from Interest (which
-- signals romantic interest to the other party) - never visible to the favorited profile.

CREATE TABLE `favorites` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `favorited_profile_id` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_favorites_profile_pair` (`profile_id`, `favorited_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
