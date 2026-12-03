import { ADMIN_PERMISSIONS, AGENT_PERMISSIONS } from '../core/constants/wallet-access.constants';

/** One sidebar link. `labelKey` is a translation key; `permission` is the screen permission key it needs. */
export interface NavItem {
  path: string;
  labelKey: string;
  /** bootstrap-icons class, e.g. `bi-wallet2`. */
  icon: string;
  permission: string;
  /** Active only on this exact URL (an area's landing page, so it is not highlighted on every child screen). */
  exact?: boolean;
}

/** A titled group of sidebar links. */
export interface NavSection {
  id: string;
  labelKey: string;
  items: readonly NavItem[];
}

/** The sidebar menu, in steps: 1 Access, 2 Configuration, 3 Daily operations. A link is shown only when the user may open its screen; an empty section is hidden. */
export const NAV_SECTIONS: readonly NavSection[] = [
  // Step 1 - Access: who can use the wallet (the agent / personal wallet screens).
  {
    id: 'access',
    labelKey: 'walletApp.nav.sections.access',
    items: [
      { path: '/agent', labelKey: 'walletApp.nav.items.agentWallet', icon: 'bi-wallet2', permission: AGENT_PERMISSIONS.viewWallet, exact: true },
      { path: '/agent/load', labelKey: 'walletApp.nav.items.agentLoad', icon: 'bi-plus-circle', permission: AGENT_PERMISSIONS.loadWallet },
      { path: '/agent/customers', labelKey: 'walletApp.nav.items.agentCustomers', icon: 'bi-people', permission: AGENT_PERMISSIONS.viewCustomers },
      // Money movement (hidden for now, own section later): { path: '/agent/team', labelKey: 'walletApp.nav.items.agentTeam', icon: 'bi-diagram-3', permission: AGENT_PERMISSIONS.distributeTeam },
      // Money movement (hidden for now, own section later): { path: '/agent/team/movement', labelKey: 'walletApp.nav.items.agentTeamMovement', icon: 'bi-bar-chart-steps', permission: AGENT_PERMISSIONS.viewTeamMovement },
      { path: '/agent/earnings', labelKey: 'walletApp.nav.items.agentEarnings', icon: 'bi-graph-up-arrow', permission: AGENT_PERMISSIONS.viewEarnings },
    ],
  },
  // Step 2 - Configuration: set-up of the wallet's own accounts.
  {
    id: 'configuration',
    labelKey: 'walletApp.nav.sections.configuration',
    items: [
      { path: '/admin/system-accounts', labelKey: 'walletApp.nav.items.adminSystemAccounts', icon: 'bi-bank', permission: ADMIN_PERMISSIONS.overview },
    ],
  },
  // Step 3 - Daily operations: overview, books, reports and reconciliation.
  {
    id: 'operations',
    labelKey: 'walletApp.nav.sections.operations',
    items: [
      { path: '/admin', labelKey: 'walletApp.nav.items.adminOverview', icon: 'bi-speedometer2', permission: ADMIN_PERMISSIONS.overview, exact: true },
      { path: '/admin/journals', labelKey: 'walletApp.nav.items.adminJournals', icon: 'bi-journal-text', permission: ADMIN_PERMISSIONS.journals },
      { path: '/admin/reports', labelKey: 'walletApp.nav.items.adminReports', icon: 'bi-file-earmark-bar-graph', permission: ADMIN_PERMISSIONS.reports },
      { path: '/admin/reconciliation', labelKey: 'walletApp.nav.items.adminReconciliation', icon: 'bi-arrow-left-right', permission: ADMIN_PERMISSIONS.reconciliation },
    ],
  },
];
