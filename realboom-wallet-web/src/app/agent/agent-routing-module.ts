import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../core/guards/permission.guard';
import { AGENT_WALLET_PERMISSIONS, AGENT_WALLET_ROUTE_PATHS, AGENT_WALLET_SCREEN_KEYS } from './agent-wallet.constants';
import { AgentWalletCash } from './cash/agent-wallet-cash';
import { AgentWalletCustomers } from './customers/agent-wallet-customers';
import { AgentWalletCustomerStatement } from './customers/statement/agent-wallet-customer-statement';
import { AgentWalletEarnings } from './earnings/agent-wallet-earnings';
import { AgentWalletLoad } from './load/agent-wallet-load';
import { AgentWalletOverview } from './overview/agent-wallet-overview';
import { AgentWalletTeam } from './team/agent-wallet-team';
import { AgentWalletTeamMovement } from './team-movement/agent-wallet-team-movement';
import { AgentWalletTransactions } from './transactions/agent-wallet-transactions';

/** Mounted at /agent. Each screen declares its permission key and its audit screen key. */
const routes: Routes = [
  {
    path: AGENT_WALLET_ROUTE_PATHS.overview,
    pathMatch: 'full',
    component: AgentWalletOverview,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.view, screenKey: AGENT_WALLET_SCREEN_KEYS.overview },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.load,
    component: AgentWalletLoad,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.load, screenKey: AGENT_WALLET_SCREEN_KEYS.load },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.transactions,
    component: AgentWalletTransactions,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.view, screenKey: AGENT_WALLET_SCREEN_KEYS.transactions },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.customers,
    component: AgentWalletCustomers,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.customers, screenKey: AGENT_WALLET_SCREEN_KEYS.customers },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.customerStatement,
    component: AgentWalletCustomerStatement,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.customers, screenKey: AGENT_WALLET_SCREEN_KEYS.customerStatement },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.team,
    component: AgentWalletTeam,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.team, screenKey: AGENT_WALLET_SCREEN_KEYS.team },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.teamMovement,
    component: AgentWalletTeamMovement,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.teamMovement, screenKey: AGENT_WALLET_SCREEN_KEYS.teamMovement },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.cash,
    component: AgentWalletCash,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.cash, screenKey: AGENT_WALLET_SCREEN_KEYS.cash },
  },
  {
    path: AGENT_WALLET_ROUTE_PATHS.earnings,
    component: AgentWalletEarnings,
    canActivate: [permissionGuard],
    data: { permission: AGENT_WALLET_PERMISSIONS.earnings, screenKey: AGENT_WALLET_SCREEN_KEYS.earnings },
  },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class AgentRoutingModule {}
