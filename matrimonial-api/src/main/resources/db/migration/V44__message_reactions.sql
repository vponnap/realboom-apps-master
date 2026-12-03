-- Emoji reactions on chat messages: one per member of the conversation (sender of the message, and the other member).
-- Nullable: a message nobody reacted to has neither.

ALTER TABLE `messages`
  ADD COLUMN `sender_reaction` varchar(32) DEFAULT NULL,
  ADD COLUMN `recipient_reaction` varchar(32) DEFAULT NULL;
