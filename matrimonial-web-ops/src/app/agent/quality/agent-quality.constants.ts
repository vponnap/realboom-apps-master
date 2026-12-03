import { ComplaintCategory, ComplaintStatus } from './agent-quality.models';

const NS = 'matrimonyOps.agent.quality';

/** Privileges (exact names in privilege.json) behind the quality screens. */
export const AGENT_QUALITY_PRIVILEGES = {
  listComplaints: 'MATRIMONY_FRANCHISE_COMPLAINT_LIST',
  actOnComplaint: 'MATRIMONY_FRANCHISE_COMPLAINT_UPDATE',
  listRatings: 'MATRIMONY_FRANCHISE_AGENT_RATING_LIST',
} as const;

/** Translation keys of the complaint categories and statuses; a code with no key is shown as it is. */
export const COMPLAINT_CATEGORY_KEYS: Readonly<Record<ComplaintCategory, string>> = {
  NO_RESPONSE: `${NS}.categories.NO_RESPONSE`,
  CONDUCT: `${NS}.categories.CONDUCT`,
  FEES: `${NS}.categories.FEES`,
  OTHER: `${NS}.categories.OTHER`,
};
export const COMPLAINT_STATUS_KEYS: Readonly<Record<ComplaintStatus, string>> = {
  OPEN: `${NS}.statuses.OPEN`,
  ESCALATED: `${NS}.statuses.ESCALATED`,
  RESOLVED: `${NS}.statuses.RESOLVED`,
};

/** The scores of a rating, highest first, for the distribution. */
export const RATING_SCORES: readonly string[] = ['5', '4', '3', '2', '1'];

export const AGENT_QUALITY_KEYS = {
  loadFailed: `${NS}.errors.loadFailed`,
  failed: `${NS}.errors.failed`,
  needResolution: `${NS}.errors.needResolution`,
  enterAgent: `${NS}.errors.enterAgent`,
  resolved: `${NS}.toast.resolved`,
  escalated: `${NS}.toast.escalated`,
} as const;
