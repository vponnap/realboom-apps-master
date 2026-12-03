-- A success story can come from a confirmed broker-led proposal (with proof). review_status is a varchar, so MARRIED needs no change.
ALTER TABLE success_stories
  ADD COLUMN IF NOT EXISTS proposal_id varchar(255) NULL,
  ADD COLUMN IF NOT EXISTS proof_document_id varchar(100) NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_success_stories_proposal_id ON success_stories (proposal_id);
