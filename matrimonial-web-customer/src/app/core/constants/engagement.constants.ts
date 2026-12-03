import { AgentRequestStatus, EngagementPolicy } from '../models/engagement.models';

/** Paths below the matrimony API base. */
export const ENGAGEMENT_POLICY_PATH = '/engagement-policy';
export const AGENT_REQUESTS_PATH = '/agent-requests';

/** What is assumed when the policy cannot be read: today's behaviour, nothing hidden or locked. */
export const ENGAGEMENT_FALLBACK: EngagementPolicy = {
  mode: 'SELF_SERVICE',
  operatingModel: null,
  directInterestAllowed: true,
  chatAllowed: true,
  contactDisclosureAllowed: true,
  personalDetailsEditable: true,
};

/** Error codes of the API in agent-led mode, and the translation key shown for each. */
export const ENGAGEMENT_ERROR_KEYS: Readonly<Record<string, string>> = {
  AGENT_LED_ENGAGEMENT: 'customerApp.agent.errors.agentLed',
  PERSONAL_DETAILS_LOCKED: 'customerApp.agent.errors.detailsLocked',
  CONTACT_INFO_NOT_ALLOWED: 'customerApp.agent.errors.contactInfo',
};

/** Error codes of a failed withdraw, and the translation key shown for each (the agent already started on the request). */
export const WITHDRAW_ERROR_KEYS: Readonly<Record<string, string>> = {
  INVALID_PROPOSAL: 'customerApp.agent.errors.alreadyStarted',
};

/** Translation key of each agent request status. */
export const AGENT_REQUEST_STATUS_KEYS: Readonly<Record<AgentRequestStatus, string>> = {
  REQUESTED: 'customerApp.agent.status.REQUESTED',
  IN_PROGRESS: 'customerApp.agent.status.IN_PROGRESS',
  MEETING: 'customerApp.agent.status.MEETING',
  FAMILY_TALKS: 'customerApp.agent.status.FAMILY_TALKS',
  MARRIED: 'customerApp.agent.status.MARRIED',
  CLOSED: 'customerApp.agent.status.CLOSED',
};

/** Tone of the status badge (same tones as interests). */
export const AGENT_REQUEST_STATUS_TONES: Readonly<Record<AgentRequestStatus, 'success' | 'warning' | 'danger'>> = {
  REQUESTED: 'warning',
  IN_PROGRESS: 'warning',
  MEETING: 'success',
  FAMILY_TALKS: 'success',
  MARRIED: 'success',
  CLOSED: 'danger',
};

/** Menu items that depend on a policy switch. */
export const NAV_CHAT_PATH = '/messages';
export const NAV_CONTACT_PATHS: readonly string[] = ['/credits'];
