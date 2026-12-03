-- File bytes now live in Rider_DMS. This table keeps one row per file (owner, type, verification) and where DMS holds it.
-- Rows written before the move still carry their bytes in `content` until they are migrated, so it can no longer be NOT NULL.
ALTER TABLE media ALTER COLUMN content DROP NOT NULL;
ALTER TABLE media ADD COLUMN dms_document_id varchar(255) NULL;
ALTER TABLE media ADD COLUMN dms_object_key varchar(512) NULL;
