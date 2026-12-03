-- Evolves the boolean per-event-type opt-in/opt-out (V12) into a per-event-type delivery
-- channel choice (PUSH/EMAIL/SMS/NONE) - true becomes PUSH (the old default), false becomes
-- NONE, preserving every existing row's effective behavior exactly.

ALTER TABLE `notification_preferences`
  ADD COLUMN `new_interest_channel` varchar(10) NULL,
  ADD COLUMN `interest_accepted_channel` varchar(10) NULL,
  ADD COLUMN `new_match_channel` varchar(10) NULL,
  ADD COLUMN `new_message_channel` varchar(10) NULL;

UPDATE `notification_preferences`
SET `new_interest_channel` = IF(`new_interest_enabled` = 1, 'PUSH', 'NONE'),
    `interest_accepted_channel` = IF(`interest_accepted_enabled` = 1, 'PUSH', 'NONE'),
    `new_match_channel` = IF(`new_match_enabled` = 1, 'PUSH', 'NONE'),
    `new_message_channel` = IF(`new_message_enabled` = 1, 'PUSH', 'NONE');

ALTER TABLE `notification_preferences`
  DROP COLUMN `new_interest_enabled`,
  DROP COLUMN `interest_accepted_enabled`,
  DROP COLUMN `new_match_enabled`,
  DROP COLUMN `new_message_enabled`;
