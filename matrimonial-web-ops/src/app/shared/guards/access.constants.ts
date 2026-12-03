/** Route `data` key holding the screen permission key (as in Rider_Web's menu and rou-shared-lib's ROU_PERMISSION_PRIVILEGES). */
export const ROUTE_PERMISSION_DATA_KEY = 'permission';

/** Screen permission keys of the portal's routes (the same keys as the host menu, so the menu and the guard agree). */
export const MATRIMONY_ROUTE_PERMISSIONS = {
  dashboard: 'view_matrimony_dashboard',
  insights: 'view_matrimony_insights',
  profileReview: 'view_matrimony_profile_review',
  reports: 'view_matrimony_reports',
  photoVerification: 'view_matrimony_photo_verification',
  successStories: 'view_matrimony_success_stories',
  rmCases: 'view_matrimony_rm_cases',
  platformConfig: 'view_matrimony_platform_config',
  activations: 'view_matrimony_activations',
  matchDigest: 'view_matrimony_match_digest',
  blocks: 'view_matrimony_blocks',
  payments: 'view_matrimony_payments',
  subscriptionPlans: 'view_matrimony_subscription_plans',
  operationalSettings: 'view_matrimony_operational_settings',
  /**
   * The ops audit log (`GET /ops/audit-logs`) has no entry in privilege.json yet, so it borrows the ops dashboard's key
   * (HQ staff only) until its own privilege is approved and added.
   */
  auditLog: 'view_matrimony_dashboard',
  agentDashboard: 'view_matrimony_agent',
  agentAddCustomer: 'view_matrimony_agent_add_customer',
  agentBiodata: 'view_matrimony_agent_biodata',
  agentConsent: 'view_matrimony_agent_consent',
  agentMedia: 'view_matrimony_agent_media',
  agentProposals: 'view_matrimony_agent_proposals',
  agentComplaints: 'view_matrimony_agent_complaints',
  agentRatings: 'view_matrimony_agent_ratings',
  agentFunnel: 'view_matrimony_agent_funnel',
  agentReassign: 'view_matrimony_agent_reassign',
} as const;

/**
 * Where a user is sent when they open a screen their privileges do not unlock: the first of these they may open, as a
 * child path of the portal. HQ staff land on the dashboard, agents and franchise staff on their own desk.
 */
export const PORTAL_LANDINGS: readonly { path: string; permission: string }[] = [
  { path: 'dashboard', permission: MATRIMONY_ROUTE_PERMISSIONS.dashboard },
  { path: 'agent', permission: MATRIMONY_ROUTE_PERMISSIONS.agentDashboard },
];
