const NS = 'matrimonyOps.agent.reassign';

/** Privileges (exact names in privilege.json) behind the actions of the reassign screen. */
export const AGENT_REASSIGN_PRIVILEGES = {
  oneCustomer: 'MATRIMONY_FRANCHISE_CUSTOMER_AGENT_UPDATE',
  allCustomers: 'MATRIMONY_FRANCHISE_AGENT_CUSTOMER_REASSIGN_CREATE',
} as const;

export const AGENT_REASSIGN_KEYS = {
  enterCustomer: `${NS}.errors.enterCustomer`,
  enterAgent: `${NS}.errors.enterAgent`,
  failed: `${NS}.errors.failed`,
  moved: `${NS}.toast.moved`,
  bulkMoved: `${NS}.toast.bulkMoved`,
} as const;
