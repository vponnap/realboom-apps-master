/** Stage codes of a proposal (strings of the API; never translated or renamed). */
export type AgentWorkStage = string;

/** A meeting of one of the agent's customers in the coming week. */
export interface AgentUpcomingMeeting {
  proposalId: string;
  customerAName: string | null;
  customerBName: string | null;
  meetingAt: string;
  venue: string | null;
}

/** What `GET /agent/dashboard` answers. */
export interface AgentWork {
  customers: number;
  customersByStatus: Record<string, number>;
  openLeads: number;
  leadsByStage: Record<AgentWorkStage, number>;
  overdueRequests: number;
  successes: number;
  meetingsThisWeek: AgentUpcomingMeeting[];
}
