-- A single cross-domain "who did what when" feed over ops actions that already keep their
-- own domain-specific review trail (profile_reviews, reports.resolution_notes, etc.) -
-- this doesn't replace those, it's an additional unified activity view over them.

CREATE TABLE `audit_logs` (
  `id` varchar(255) NOT NULL,
  `actor_user_id` varchar(255) NOT NULL,
  `action` varchar(40) NOT NULL,
  `entity_type` varchar(40) NOT NULL,
  `entity_id` varchar(255) NOT NULL,
  `details` varchar(2000) NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IX_audit_logs_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
