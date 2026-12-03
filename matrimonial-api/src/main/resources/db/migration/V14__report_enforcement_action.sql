-- The real consequence (if any) applied to the reported customer's account when a report
-- is actioned - previously "ACTIONED" only meant notes were written, nothing enforced.

ALTER TABLE `reports`
  ADD COLUMN `enforcement_action` varchar(20) NULL;
