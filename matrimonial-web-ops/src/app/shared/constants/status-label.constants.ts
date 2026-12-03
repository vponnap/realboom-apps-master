import { AccountStatus } from '../models/models';

/**
 * Translation keys for the account-status codes the API sends. The codes themselves stay untranslated
 * (they go to and come from the backend); screens show the translated label and fall back to the raw
 * code when no key exists (see `translateOrFallback`).
 */
export const ACCOUNT_STATUS_LABEL_KEYS: Record<AccountStatus, string> = {
  ACTIVE: 'matrimonyOps.shared.accountStatus.ACTIVE',
  DEACTIVATED: 'matrimonyOps.shared.accountStatus.DEACTIVATED',
  DELETED: 'matrimonyOps.shared.accountStatus.DELETED',
  SUSPENDED: 'matrimonyOps.shared.accountStatus.SUSPENDED',
  PENDING_ACTIVATION: 'matrimonyOps.shared.accountStatus.PENDING_ACTIVATION',
};

/** Translation keys for an on/off `active` flag. */
export const ACTIVE_LABEL_KEY = 'matrimonyOps.shared.common.active';
export const INACTIVE_LABEL_KEY = 'matrimonyOps.shared.common.inactive';
