import { AgentRequestStatus } from '../models/engagement.models';
import { AGENT_REQUEST_STATUS_KEYS, ENGAGEMENT_ERROR_KEYS, WITHDRAW_ERROR_KEYS } from '../constants/engagement.constants';

/** The `errorCode` a failed API call carries, or null. */
function codeOf(error: unknown): string | null {
  const body = (error as { error?: { errorCode?: unknown } } | null)?.error;
  return typeof body?.errorCode === 'string' ? body.errorCode : null;
}

/** Translation key for an agent-led refusal (AGENT_LED_ENGAGEMENT, PERSONAL_DETAILS_LOCKED), or null for any other error. */
export function engagementErrorKey(error: unknown): string | null {
  const code = codeOf(error);
  return code ? (ENGAGEMENT_ERROR_KEYS[code] ?? null) : null;
}

/** Translation key for a failed withdraw (INVALID_PROPOSAL: the agent already started), or null for any other error. */
export function withdrawErrorKey(error: unknown): string | null {
  const code = codeOf(error);
  return code ? (WITHDRAW_ERROR_KEYS[code] ?? null) : null;
}

/** Translation key of an agent request status. */
export function agentStatusKey(status: AgentRequestStatus): string {
  return AGENT_REQUEST_STATUS_KEYS[status];
}
