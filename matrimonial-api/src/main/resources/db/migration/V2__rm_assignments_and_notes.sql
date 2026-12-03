-- Assisted matchmaking (RM assignment/notes) slice - Hibernate no longer creates
-- tables itself (ddl-auto=validate since the Flyway baseline), so every schema
-- change from here on needs its own migration file.

CREATE TABLE `rm_assignments` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `ops_user_id` varchar(255) NOT NULL,
  `assigned_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_rm_assignments_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `rm_notes` (
  `id` varchar(255) NOT NULL,
  `profile_id` varchar(255) NOT NULL,
  `ops_user_id` varchar(255) NOT NULL,
  `note` varchar(2000) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_rm_notes_profile_id` (`profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
