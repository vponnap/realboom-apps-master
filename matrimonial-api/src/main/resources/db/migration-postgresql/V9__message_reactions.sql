-- Emoji reactions on chat messages: one per member of the conversation (sender of the message, and the other member).
-- Nullable: a message nobody reacted to has neither. PostgreSQL counterpart of the MySQL migration V44__message_reactions.
-- IF NOT EXISTS: harmless when the columns were already added by hand.

ALTER TABLE messages
  ADD COLUMN IF NOT EXISTS sender_reaction varchar(32),
  ADD COLUMN IF NOT EXISTS recipient_reaction varchar(32);
