import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../core/guards/permission.guard';
import { WalletAgents } from './agents/wallet-agents';
import { WalletPeriodCloseScreen } from './period-close/wallet-period-close';
import { WalletDisputes } from './disputes/wallet-disputes';
import { WalletTreasuryScreen } from './treasury/wallet-treasury';
import { WalletAlerts } from './alerts/wallet-alerts';
import { WalletDepartmentFunding } from './department-funding/wallet-department-funding';
import { WalletJournalDetail } from './journal-detail/journal-detail';
import { WalletJournals } from './journals/wallet-journals';
import { WalletOverview } from './overview/wallet-overview';
import { WalletReconciliation } from './reconciliation/reconciliation';
import { WalletReports } from './reports/wallet-reports';
import {
  ADMIN_WALLET_PERMISSIONS,
  ADMIN_WALLET_ROUTES,
  ADMIN_WALLET_SCREEN_KEYS,
  WALLET_MODE_ROUTE_DATA,
} from './shared/wallet.constants';
import { WalletSystemAccounts } from './system-accounts/system-accounts';
import { WalletTeamMovement } from './team-movement/wallet-team-movement';
import { WalletUserWallet } from './user-wallet/user-wallet';

/**
 * Routes of the admin wallet area (mounted at /admin by the app router). Each screen has its own permission key
 * (mapped to WALLET_ADMIN_* privileges in rou-shared-lib) and the same stable audit screen key as Rider_AdminWeb.
 */
const P = ADMIN_WALLET_PERMISSIONS;
const K = ADMIN_WALLET_SCREEN_KEYS;
const R = ADMIN_WALLET_ROUTES;

export const ADMIN_WALLET_ROUTE_CONFIG: Routes = [
  { path: R.overview, pathMatch: 'full', component: WalletOverview, canActivate: [permissionGuard],
    data: { permission: P.overview, screenKey: K.overview } },
  { path: R.users, component: WalletUserWallet, canActivate: [permissionGuard],
    data: { permission: P.users, screenKey: K.users } },
  { path: R.user, component: WalletUserWallet, canActivate: [permissionGuard],
    data: { permission: P.users, screenKey: K.userDetail } },
  { path: R.agents, component: WalletAgents, canActivate: [permissionGuard],
    data: { permission: P.agents, screenKey: K.agents } },
  { path: R.agent, component: WalletUserWallet, canActivate: [permissionGuard],
    data: { permission: P.agents, screenKey: K.agentDetail, [WALLET_MODE_ROUTE_DATA]: 'agent' } },
  { path: R.journals, component: WalletJournals, canActivate: [permissionGuard],
    data: { permission: P.journals, screenKey: K.journals } },
  { path: R.journal, component: WalletJournalDetail, canActivate: [permissionGuard],
    data: { permission: P.journals, screenKey: K.journalDetail } },
  { path: R.systemAccounts, component: WalletSystemAccounts, canActivate: [permissionGuard],
    data: { permission: P.overview, screenKey: K.systemAccounts } },
  { path: R.reports, component: WalletReports, canActivate: [permissionGuard],
    data: { permission: P.reports, screenKey: K.reports } },
  { path: R.reconciliation, component: WalletReconciliation, canActivate: [permissionGuard],
    data: { permission: P.reconciliation, screenKey: K.reconciliation } },
  { path: R.departmentFunding, component: WalletDepartmentFunding, canActivate: [permissionGuard],
    data: { permission: P.departmentFunding, screenKey: K.departmentFunding } },
  { path: R.alerts, component: WalletAlerts, canActivate: [permissionGuard],
    data: { permission: P.alerts, screenKey: K.alerts } },
  { path: R.periodClose, component: WalletPeriodCloseScreen, canActivate: [permissionGuard],
    data: { permission: P.periodClose, screenKey: K.periodClose } },
  { path: R.disputes, component: WalletDisputes, canActivate: [permissionGuard],
    data: { permission: P.disputes, screenKey: K.disputes } },
  { path: R.treasury, component: WalletTreasuryScreen, canActivate: [permissionGuard],
    data: { permission: P.treasury, screenKey: K.treasury } },
  { path: R.teamMovement, component: WalletTeamMovement, canActivate: [permissionGuard],
    data: { permission: P.teamMovement, screenKey: K.teamMovement } },
];

@NgModule({
  imports: [RouterModule.forChild(ADMIN_WALLET_ROUTE_CONFIG)],
  exports: [RouterModule],
})
export class AdminRoutingModule {}
