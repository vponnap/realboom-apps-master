-- "Delete for everyone" for chat messages: soft-delete via deleted_at, content
-- redacted in MessageResponse once set, not physically erased from the row.

ALTER TABLE `messages`
  ADD COLUMN `deleted_at` datetime(6) NULL;
