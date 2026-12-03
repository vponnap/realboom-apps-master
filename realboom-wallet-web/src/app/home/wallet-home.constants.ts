import { HomeSection } from './wallet-home.models';

/**
 * The Wallet home, organised by what a person is trying to do. Every card points at a screen that already exists and
 * carries that screen's own permission key, so the home can never show something the person cannot open.
 */
export const WALLET_HOME_SECTIONS: readonly HomeSection[] = [
  {
    titleKey: 'walletHome.sections.addCredits',
    cards: [
      // Money movement (hidden for now, see the Wallet sidebar): { titleKey: 'walletHome.cards.fundHeads.title', descriptionKey: 'walletHome.cards.fundHeads.text', icon: 'bi-cash-coin', path: '/admin/department-funding', permission: 'view_wallet_department_funding' },
      { titleKey: 'walletHome.cards.addToPerson.title', descriptionKey: 'walletHome.cards.addToPerson.text', icon: 'bi-person-plus', path: '/admin/users', permission: 'view_wallet_users' },
      { titleKey: 'walletHome.cards.loadCustomer.title', descriptionKey: 'walletHome.cards.loadCustomer.text', icon: 'bi-plus-circle', path: '/agent/load', permission: 'load_agent_wallet' },
    ],
  },
  {
    titleKey: 'walletHome.sections.myMoney',
    cards: [
      { titleKey: 'walletHome.cards.myBalance.title', descriptionKey: 'walletHome.cards.myBalance.text', icon: 'bi-wallet2', path: '/agent', permission: 'view_agent_wallet' },
      { titleKey: 'walletHome.cards.myHistory.title', descriptionKey: 'walletHome.cards.myHistory.text', icon: 'bi-clock-history', path: '/agent/transactions', permission: 'view_agent_wallet' },
      { titleKey: 'walletHome.cards.handOverCash.title', descriptionKey: 'walletHome.cards.handOverCash.text', icon: 'bi-cash-stack', path: '/agent/cash', permission: 'hand_over_cash' },
      { titleKey: 'walletHome.cards.myEarnings.title', descriptionKey: 'walletHome.cards.myEarnings.text', icon: 'bi-graph-up-arrow', path: '/agent/earnings', permission: 'view_agent_earnings' },
      { titleKey: 'walletHome.cards.myCustomers.title', descriptionKey: 'walletHome.cards.myCustomers.text', icon: 'bi-people', path: '/agent/customers', permission: 'view_agent_customers' },
    ],
  },
  // Money movement section (share with my team, where did credits go): hidden for now, uncomment to show it again.
  // {
  // titleKey: 'walletHome.sections.team',
  // cards: [
  // { titleKey: 'walletHome.cards.shareTeam.title', descriptionKey: 'walletHome.cards.shareTeam.text', icon: 'bi-diagram-3', path: '/agent/team', permission: 'distribute_team_wallet' },
  // { titleKey: 'walletHome.cards.whereTeam.title', descriptionKey: 'walletHome.cards.whereTeam.text', icon: 'bi-bar-chart-steps', path: '/agent/team/movement', permission: 'view_team_movement' },
  // { titleKey: 'walletHome.cards.whereAdmin.title', descriptionKey: 'walletHome.cards.whereAdmin.text', icon: 'bi-bar-chart-steps', path: '/admin/team-movement', permission: 'view_wallet_team_movement' },
  // ],
  // },
  {
    titleKey: 'walletHome.sections.finance',
    cards: [
      { titleKey: 'walletHome.cards.overview.title', descriptionKey: 'walletHome.cards.overview.text', icon: 'bi-speedometer2', path: '/admin', permission: 'view_wallet_overview' },
      { titleKey: 'walletHome.cards.approvals.title', descriptionKey: 'walletHome.cards.approvals.text', icon: 'bi-patch-check', path: '/admin/change-requests', permission: 'review_changes', external: true },
      { titleKey: 'walletHome.cards.journals.title', descriptionKey: 'walletHome.cards.journals.text', icon: 'bi-journal-text', path: '/admin/journals', permission: 'view_wallet_journals' },
      { titleKey: 'walletHome.cards.reconciliation.title', descriptionKey: 'walletHome.cards.reconciliation.text', icon: 'bi-arrow-left-right', path: '/admin/reconciliation', permission: 'view_wallet_reconciliation' },
      { titleKey: 'walletHome.cards.reports.title', descriptionKey: 'walletHome.cards.reports.text', icon: 'bi-file-earmark-bar-graph', path: '/admin/reports', permission: 'view_wallet_reports' },
    ],
  },
  {
    titleKey: 'walletHome.sections.setup',
    cards: [
      { titleKey: 'walletHome.cards.agents.title', descriptionKey: 'walletHome.cards.agents.text', icon: 'bi-shop', path: '/admin/agents', permission: 'view_wallet_agents' },
      { titleKey: 'walletHome.cards.systemAccounts.title', descriptionKey: 'walletHome.cards.systemAccounts.text', icon: 'bi-bank', path: '/admin/system-accounts', permission: 'view_wallet_overview' },
    ],
  },
];

/** Permission key of the wallet overview screen; the home draws the platform figures only for someone who may open it. */
export const WALLET_HOME_OVERVIEW_PERMISSION = 'view_wallet_overview';

/** Permission key of the reconciliation screen, which the briefing links to when a run found mismatches. */
export const WALLET_HOME_RECONCILIATION_PERMISSION = 'view_wallet_reconciliation';

/** The headline figures of the overview, in card order: which field they read, their icon and translation key (under `walletHome.kpis`). */
export const WALLET_HOME_KPIS: readonly { field: 'totalLiability' | 'customerOutstanding' | 'agentFloatOutstanding' | 'agentEarningsOwed' | 'customerCount' | 'agentCount'; kind: 'amount' | 'count'; icon: string; labelKey: string }[] = [
  { field: 'totalLiability', kind: 'amount', icon: 'bi-bank', labelKey: 'walletHome.kpis.totalLiability' },
  { field: 'customerOutstanding', kind: 'amount', icon: 'bi-wallet2', labelKey: 'walletHome.kpis.customerOutstanding' },
  { field: 'agentFloatOutstanding', kind: 'amount', icon: 'bi-briefcase-fill', labelKey: 'walletHome.kpis.agentFloat' },
  { field: 'agentEarningsOwed', kind: 'amount', icon: 'bi-cash-coin', labelKey: 'walletHome.kpis.agentEarnings' },
  { field: 'customerCount', kind: 'count', icon: 'bi-people-fill', labelKey: 'walletHome.kpis.customers' },
  { field: 'agentCount', kind: 'count', icon: 'bi-person-badge-fill', labelKey: 'walletHome.kpis.agents' },
];
