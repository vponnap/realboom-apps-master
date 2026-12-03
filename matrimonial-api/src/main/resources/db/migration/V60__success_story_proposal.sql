-- A success story can come from a confirmed broker-led proposal (with proof), and a married profile gets its own review status.
ALTER TABLE `success_stories`
  ADD COLUMN `proposal_id` varchar(255) NULL,
  ADD COLUMN `proof_document_id` varchar(100) NULL;
CREATE UNIQUE INDEX `UX_success_stories_proposal_id` ON `success_stories` (`proposal_id`);
ALTER TABLE `profiles`
  MODIFY COLUMN `review_status` enum('APPROVED','PENDING_REVIEW','REJECTED','MARRIED') NOT NULL;
