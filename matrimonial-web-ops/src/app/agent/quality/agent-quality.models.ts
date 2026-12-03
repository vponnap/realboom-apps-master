/** What a complaint is about (codes of the API; never translated or renamed). */
export type ComplaintCategory = 'NO_RESPONSE' | 'CONDUCT' | 'FEES' | 'OTHER';

/** Where a complaint stands. */
export type ComplaintStatus = 'OPEN' | 'ESCALATED' | 'RESOLVED';

/** A complaint as staff see it. */
export interface Complaint {
  id: string;
  category: ComplaintCategory;
  message: string;
  status: ComplaintStatus;
  agentUserId: string | null;
  franchiseId: string | null;
  customerUserId: string | null;
  customerName: string | null;
  resolution: string | null;
  createdAt: string;
  franchiseDueAt: string | null;
  escalatedAt: string | null;
  resolvedAt: string | null;
}

/** Body of `PUT /agent/franchise/complaints/{id}`. */
export interface ComplaintActionRequest {
  action: 'RESOLVE' | 'ESCALATE';
  resolution: string | null;
}

/** One recent rating, without the customer. */
export interface RecentRating {
  score: number;
  comment: string | null;
  createdAt: string;
}

/** How customers rate an agent. */
export interface AgentRatingSummary {
  agentUserId: string;
  count: number;
  average: number;
  distribution: Record<string, number>;
  recent: RecentRating[];
}
