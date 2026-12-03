-- "Not interested" on a suggested match: a private, one-directional hide that keeps a
-- profile out of the viewer's own suggestion list. Distinct from `blocks` (mutual, hides
-- the profile everywhere including search, stops all interaction) and from `interests`
-- (which the other party sees) - a dismissed profile is never notified, stays findable in
-- search, and can still send an interest.

CREATE TABLE `dismissed_suggestions` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `dismissed_profile_id` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_dismissed_suggestions_pair` (`profile_id`, `dismissed_profile_id`),
  KEY `IDX_dismissed_suggestions_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
