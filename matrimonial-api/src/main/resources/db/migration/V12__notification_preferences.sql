-- Per-user, per-event-type push opt-in/opt-out. No row means "everything enabled" - a row
-- is only created the first time a user actually changes a default (see
-- NotificationPreferenceService.getOrDefault-style logic).

CREATE TABLE `notification_preferences` (
  `id` varchar(255) NOT NULL,
  `user_id` varchar(255) NOT NULL,
  `new_interest_enabled` bit(1) NOT NULL DEFAULT b'1',
  `interest_accepted_enabled` bit(1) NOT NULL DEFAULT b'1',
  `new_match_enabled` bit(1) NOT NULL DEFAULT b'1',
  `new_message_enabled` bit(1) NOT NULL DEFAULT b'1',
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_notification_preferences_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
