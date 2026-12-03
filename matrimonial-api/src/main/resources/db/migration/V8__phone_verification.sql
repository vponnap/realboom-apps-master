-- Self-service phone verification, independent of the email-based auth flow - a phone
-- number is never required for registration/login. One pending OTP row per user
-- (upsert), unlike email_verification_tokens' growing history.

ALTER TABLE `users`
  ADD COLUMN `phone_number` varchar(255) NULL,
  ADD COLUMN `phone_verified` bit(1) NOT NULL DEFAULT b'0';

CREATE TABLE `phone_otps` (
  `id` varchar(255) NOT NULL,
  `user_id` varchar(255) NOT NULL,
  `phone_number` varchar(255) NOT NULL,
  `code` varchar(255) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `used` bit(1) NOT NULL DEFAULT b'0',
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_phone_otps_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
