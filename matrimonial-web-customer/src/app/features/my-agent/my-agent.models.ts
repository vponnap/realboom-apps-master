/** What a complaint is about (codes of the API; never translated or renamed). */
export type ComplaintCategory = 'NO_RESPONSE' | 'CONDUCT' | 'FEES' | 'OTHER';

/** Where a complaint stands. */
export type ComplaintStatus = 'OPEN' | 'ESCALATED' | 'RESOLVED';

/** One of the member's own complaints. */
export interface MyComplaint {
  id: string;
  category: ComplaintCategory;
  message: string;
  status: ComplaintStatus;
  resolution: string | null;
  createdAt: string;
  escalatedAt: string | null;
  resolvedAt: string | null;
}

/** Body of `POST /agent-ratings`: the member rates their own agent (the server finds the agent). */
export interface RateAgentInput {
  score: number;
  comment: string | null;
}

/** Body of `POST /complaints`. */
export interface ComplaintInput {
  category: ComplaintCategory;
  message: string;
}
