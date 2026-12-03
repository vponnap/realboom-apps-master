-- Change-password + login/security-audit fields on users, plus real per-login session
-- tracking (user_sessions, one row per issued JWT keyed by its own jti) so a user can
-- see and individually revoke one specific device/browser login - the existing
-- tokens_valid_after cutoff on users can only revoke everything before a timestamp,
-- not one specific session.

ALTER TABLE `users`
  ADD COLUMN `password_changed_at` datetime(6) NULL,
  ADD COLUMN `last_login_at` datetime(6) NULL,
  ADD COLUMN `last_failed_login_at` datetime(6) NULL,
  ADD COLUMN `failed_login_attempts` int NOT NULL DEFAULT 0;

CREATE TABLE `user_sessions` (
  `id` varchar(255) NOT NULL,
  `user_id` varchar(255) NOT NULL,
  `device` varchar(255) NOT NULL,
  `browser` varchar(255) NOT NULL,
  `ip_address` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `last_active_at` datetime(6) NOT NULL,
  `revoked` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `IDX_user_sessions_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
