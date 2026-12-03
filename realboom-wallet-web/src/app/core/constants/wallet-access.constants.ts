import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';

/** Top-level route segments of this app. */
export const APP_ROUTES = {
  login: 'login',
  agent: 'agent',
  admin: 'admin',
  home: 'home',
} as const;

/** Audit screen key of the wallet home (the landing page of the portal). Never rename once released. */
export const WALLET_HOME_SCREEN_KEY = 'wallet.home';

/** Screen permission keys of the agent wallet (rou-shared-lib ROU_PERMISSION_PRIVILEGES). */
export const AGENT_PERMISSIONS = {
  viewWallet: 'view_agent_wallet',
  loadWallet: 'load_agent_wallet',
  viewCustomers: 'view_agent_customers',
  viewEarnings: 'view_agent_earnings',
  distributeTeam: 'distribute_team_wallet',
  viewTeamMovement: 'view_team_movement',
  handOverCash: 'hand_over_cash',
} as const;

/** Screen permission keys of the admin wallet. */
export const ADMIN_PERMISSIONS = {
  overview: 'view_wallet_overview',
  users: 'view_wallet_users',
  agents: 'view_wallet_agents',
  journals: 'view_wallet_journals',
  reports: 'view_wallet_reports',
  reconciliation: 'view_wallet_reconciliation',
  teamMovement: 'view_wallet_team_movement',
  departmentFunding: 'view_wallet_department_funding',
  alerts: 'view_wallet_alerts',
  periodClose: 'view_wallet_period_close',
  disputes: 'view_wallet_disputes',
  treasury: 'view_wallet_treasury',
} as const;

/** Prefix shared by every admin wallet permission key in rou-shared-lib's privilege map. */
export const ADMIN_WALLET_PERMISSION_PREFIX = 'view_wallet_';

/** Permission keys that make a user an agent of this portal. */
export const AGENT_WALLET_PERMISSION_KEYS: readonly string[] = Object.values(AGENT_PERMISSIONS);

/**
 * Permission keys that make a user an administrator of this portal: every `view_wallet_*` key in the shared
 * privilege map (taken from the library, so a key added there is picked up without a change here).
 */
export const ADMIN_WALLET_PERMISSION_KEYS: readonly string[] = Object.keys(ROU_PERMISSION_PRIVILEGES).filter((key) =>
  key.startsWith(ADMIN_WALLET_PERMISSION_PREFIX),
);

/** Every permission key that lets a user into this portal at all. */
export const WALLET_PORTAL_PERMISSION_KEYS: readonly string[] = [
  ...AGENT_WALLET_PERMISSION_KEYS,
  ...ADMIN_WALLET_PERMISSION_KEYS,
];

/** Route `data` key naming the screen permission key permissionGuard checks. */
export const ROUTE_PERMISSION_DATA_KEY = 'permission';

/**
 * Where a signed-in user lands, in order of preference: the first screen they may open. Administrators start in the
 * admin area, agents in the agent area. Landing on a screen the user can open (rather than an area root) avoids a
 * redirect loop for someone who may use an area but not its overview.
 */
export const LANDING_SCREENS: readonly { readonly path: string; readonly permission: string }[] = [
  { path: `/${APP_ROUTES.admin}`, permission: ADMIN_PERMISSIONS.overview },
  { path: `/${APP_ROUTES.admin}/users`, permission: ADMIN_PERMISSIONS.users },
  { path: `/${APP_ROUTES.admin}/agents`, permission: ADMIN_PERMISSIONS.agents },
  { path: `/${APP_ROUTES.admin}/journals`, permission: ADMIN_PERMISSIONS.journals },
  { path: `/${APP_ROUTES.admin}/reports`, permission: ADMIN_PERMISSIONS.reports },
  { path: `/${APP_ROUTES.admin}/reconciliation`, permission: ADMIN_PERMISSIONS.reconciliation },
  { path: `/${APP_ROUTES.agent}`, permission: AGENT_PERMISSIONS.viewWallet },
  { path: `/${APP_ROUTES.agent}/load`, permission: AGENT_PERMISSIONS.loadWallet },
  { path: `/${APP_ROUTES.agent}/customers`, permission: AGENT_PERMISSIONS.viewCustomers },
  { path: `/${APP_ROUTES.agent}/earnings`, permission: AGENT_PERMISSIONS.viewEarnings },
];
