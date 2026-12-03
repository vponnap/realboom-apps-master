/** What `PUT /agent/franchise/customers/{userId}/agent` answers. */
export interface CustomerAgentAssignment {
  customerUserId: string;
  agentUserId: string | null;
  franchiseId: string | null;
  previousAgentUserId: string | null;
  assignedAt: string;
  reason: string | null;
}

/** Body of both reassign calls; a null agent puts the customers in the franchise pool. */
export interface ReassignRequest {
  agentUserId: string | null;
  reason: string | null;
}

/** What `POST /agent/franchise/agents/{agentUserId}/reassign-customers` answers. */
export interface ReassignedCustomers {
  reassigned: number;
}
