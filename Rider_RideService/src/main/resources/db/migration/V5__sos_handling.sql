-- Operators acknowledge and resolve SOS alerts; record who and when, plus an optional note.
ALTER TABLE sos_alerts ADD COLUMN handled_by varchar(64);
ALTER TABLE sos_alerts ADD COLUMN handled_at timestamp;
ALTER TABLE sos_alerts ADD COLUMN resolution_note varchar(500);

-- The operator list filters by status and user type, newest first. V1 already created an index
-- with this name (ascending created_at), so replace it with the descending one.
DROP INDEX IF EXISTS idx_sos_alerts_status_created;
CREATE INDEX idx_sos_alerts_status_created ON sos_alerts (status, created_at DESC);
