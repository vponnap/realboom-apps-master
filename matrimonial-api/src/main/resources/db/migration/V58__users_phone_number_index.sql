-- Duplicate-mobile check when an agent adds a customer looks accounts up by phone number.
CREATE INDEX `IX_users_phone_number` ON `users` (`phone_number`);
