-- Agent-led matrimony: a proposal can be between customers of two different franchises (each side's agent mediates), and a
-- customer served by the organization itself has no franchise. Additive, plus relaxing franchise_id to nullable.
ALTER TABLE `franchise_proposals` ADD COLUMN `franchise_b_id` varchar(64);
ALTER TABLE `franchise_proposals` MODIFY COLUMN `franchise_id` varchar(64) NULL;
CREATE INDEX idx_franchise_proposals_franchise_b_id ON franchise_proposals (franchise_b_id);
