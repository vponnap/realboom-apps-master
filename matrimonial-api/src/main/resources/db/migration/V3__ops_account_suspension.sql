-- Adds SUSPENDED to users.account_status - a permanent, ops-only deactivation applied
-- by another ops user (OpsUserService.deactivateOpsUser), distinct from the existing
-- self-service DEACTIVATED status that a successful login auto-reactivates.

ALTER TABLE `users`
  MODIFY COLUMN `account_status` enum('ACTIVE','DEACTIVATED','DELETED','SUSPENDED') NOT NULL;
