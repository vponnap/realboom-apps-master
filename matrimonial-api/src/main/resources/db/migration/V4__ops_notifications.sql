-- Real, persisted ops-facing notification feed - created whenever new work lands in
-- an ops queue (profile pending review, report filed, success story submitted).
-- Separate from and unrelated to the customer-facing push notification system.

CREATE TABLE `ops_notifications` (
  `id` varchar(255) NOT NULL,
  `type` enum('PROFILE_PENDING_REVIEW','REPORT_PENDING','SUCCESS_STORY_PENDING') NOT NULL,
  `message` varchar(1000) NOT NULL,
  `related_entity_id` varchar(255) NOT NULL,
  `read` bit(1) NOT NULL DEFAULT b'0',
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_ops_notifications_read` (`read`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
