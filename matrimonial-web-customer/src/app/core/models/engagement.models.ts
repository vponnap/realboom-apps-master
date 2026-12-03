/** How members engage: on their own, or through an agent. */
export type EngagementMode = 'SELF_SERVICE' | 'AGENT_LED';

/** matrimonial-api GET /engagement-policy. */
export interface EngagementPolicy {
  mode: EngagementMode;
  operatingModel: string | null;
  directInterestAllowed: boolean;
  chatAllowed: boolean;
  contactDisclosureAllowed: boolean;
  personalDetailsEditable: boolean;
}

export type AgentRequestStatus = 'REQUESTED' | 'IN_PROGRESS' | 'MEETING' | 'FAMILY_TALKS' | 'MARRIED' | 'CLOSED';

/** matrimonial-api AgentRequest: a member's request that their agent approaches another profile. */
export interface AgentRequest {
  id: string;
  profileId: string;
  fullName: string;
  city: string | null;
  primaryPhotoId: string | null;
  status: AgentRequestStatus;
  meetingAt: string | null;
  meetingVenue: string | null;
  createdAt: string;
  updatedAt: string;
}
