-- Adds PENDING_ACTIVATION to users.account_status - the state every new customer starts in
-- until Ops confirms the offline payment and activates the account. Existing rows keep
-- their current status, so no already-registered customer is locked out by this change.

ALTER TABLE `users`
  MODIFY COLUMN `account_status` enum('ACTIVE','DEACTIVATED','DELETED','SUSPENDED','PENDING_ACTIVATION') NOT NULL;
