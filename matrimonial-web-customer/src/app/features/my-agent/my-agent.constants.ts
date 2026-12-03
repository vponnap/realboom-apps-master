import { ComplaintCategory, ComplaintStatus } from './my-agent.models';

/** Audit key of the screen; keys are queryable history, so never renamed or translated. */
export const MY_AGENT_SCREEN_KEY = 'agent.my-agent';

/** The scores a member can give. */
export const RATING_SCORES: readonly number[] = [1, 2, 3, 4, 5];

/** Limits the API enforces. */
export const RATING_COMMENT_MAX = 1000;
export const COMPLAINT_MESSAGE_MAX = 2000;

/** The categories offered, in the order shown. */
export const COMPLAINT_CATEGORIES: readonly ComplaintCategory[] = ['NO_RESPONSE', 'CONDUCT', 'FEES', 'OTHER'];

/** Tone of a complaint's status badge. */
export const COMPLAINT_STATUS_TONES: Readonly<Record<ComplaintStatus, 'warning' | 'info' | 'success'>> = {
  OPEN: 'warning',
  ESCALATED: 'info',
  RESOLVED: 'success',
};

/** API error codes with their own translated message here; any other error shows the generic one. */
export const MY_AGENT_ERROR_KEYS: Readonly<Record<string, string>> = {
  RATING_NOT_ALLOWED: 'customerApp.myAgent.errors.noAgent',
  RATING_ALREADY_GIVEN: 'customerApp.myAgent.errors.alreadyRated',
  CONTACT_INFO_NOT_ALLOWED: 'customerApp.agent.errors.contactInfo',
};
