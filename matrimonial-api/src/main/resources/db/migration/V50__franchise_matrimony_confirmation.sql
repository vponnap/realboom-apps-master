-- Franchise matrimony: the two families' confirmation of a fixed marriage and the state of the success-fee posting to the franchise ledger.
-- Additive only. One statement per column so the script runs unchanged on every supported database.

ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_a_at` datetime(6);
ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_a_mode` varchar(30);
ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_a_evidence` varchar(100);
ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_b_at` datetime(6);
ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_b_mode` varchar(30);
ALTER TABLE `franchise_proposals` ADD COLUMN `confirmed_b_evidence` varchar(100);
ALTER TABLE `franchise_proposals` ADD COLUMN `commission_status` varchar(30);
ALTER TABLE `franchise_proposals` ADD COLUMN `commission_error` varchar(500);
ALTER TABLE `franchise_proposals` ADD COLUMN `commission_posted_at` datetime(6);
CREATE INDEX idx_franchise_proposals_commission_status ON franchise_proposals (commission_status);
