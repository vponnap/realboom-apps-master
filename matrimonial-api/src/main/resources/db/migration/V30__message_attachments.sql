-- Image/document attachments on a chat message - see Message.attachmentFileRef.
-- Nullable throughout: an ordinary text message carries none of them.
--
-- `content` also drops NOT NULL, because a photo sent without a caption is a
-- message with an attachment and no text.

ALTER TABLE `messages`
  ADD COLUMN `attachment_file_ref` varchar(255) DEFAULT NULL,
  ADD COLUMN `attachment_content_type` varchar(255) DEFAULT NULL,
  ADD COLUMN `attachment_file_name` varchar(255) DEFAULT NULL,
  ADD COLUMN `attachment_size_bytes` bigint DEFAULT NULL,
  MODIFY COLUMN `content` varchar(2000) NULL,
  ADD KEY `IDX_messages_attachment_file_ref` (`attachment_file_ref`);
