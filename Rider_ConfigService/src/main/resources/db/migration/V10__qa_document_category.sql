-- V10: QA documents get a category (QA = test plan and pilot script, API = one document per API module) and a module.
-- Existing documents stay QA documents.
ALTER TABLE config_qa_document ADD COLUMN IF NOT EXISTS category varchar(8) NOT NULL DEFAULT 'QA';
ALTER TABLE config_qa_document ADD COLUMN IF NOT EXISTS module   varchar(60);
CREATE INDEX IF NOT EXISTS ix_config_qa_document_category ON config_qa_document (category, updated_at DESC, name);
