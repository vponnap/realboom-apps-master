import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { AgentRoutingModule } from './agent-routing-module';
import { AgentWalletCash } from './cash/agent-wallet-cash';
import { AgentWalletCustomers } from './customers/agent-wallet-customers';
import { AgentWalletCustomerStatement } from './customers/statement/agent-wallet-customer-statement';
import { AgentWalletEarnings } from './earnings/agent-wallet-earnings';
import { AgentWalletLoad } from './load/agent-wallet-load';
import { AgentWalletOverview } from './overview/agent-wallet-overview';
import { AgentWalletTeam } from './team/agent-wallet-team';
import { AgentWalletTeamMovement } from './team-movement/agent-wallet-team-movement';
import { AgentWalletTransactions } from './transactions/agent-wallet-transactions';
import { WalletAmountPipe } from './wallet-amount.pipe';

/** Agent wallet area (Rider_WalletService), mounted at /agent: overview, load credits, share with my team, ledger, linked customers, earnings. */
@NgModule({
  declarations: [
    AgentWalletOverview,
    AgentWalletLoad,
    AgentWalletTransactions,
    AgentWalletCustomers,
    AgentWalletCustomerStatement,
    AgentWalletEarnings,
    AgentWalletTeam,
    AgentWalletTeamMovement,
    AgentWalletCash,
    WalletAmountPipe,
  ],
  imports: [SharedModule, SharedUiModule, AgentRoutingModule],
})
export class AgentModule {}
