import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { WalletAgents } from './agents/wallet-agents';
import { WalletJournalDetail } from './journal-detail/journal-detail';
import { WalletJournals } from './journals/wallet-journals';
import { WalletScopeNote } from './shared/wallet-scope-note/wallet-scope-note';
import { WalletOverview } from './overview/wallet-overview';
import { WalletReconciliation } from './reconciliation/reconciliation';
import { WalletReports } from './reports/wallet-reports';
import { WalletAccountEntries } from './shared/account-entries/account-entries';
import { WalletValueForm } from './shared/value-form/value-form';
import { WalletPeriodCloseScreen } from './period-close/wallet-period-close';
import { WalletDisputes } from './disputes/wallet-disputes';
import { WalletTreasuryScreen } from './treasury/wallet-treasury';
import { WalletAlerts } from './alerts/wallet-alerts';
import { WalletLabelPipe, WalletTonePipe } from './shared/wallet-label.pipe';
import { PersonNamePipe } from './shared/person-name.pipe';
import { WalletSystemAccounts } from './system-accounts/system-accounts';
import { WalletDepartmentFunding } from './department-funding/wallet-department-funding';
import { WalletTeamMovement } from './team-movement/wallet-team-movement';
import { WalletUserWallet } from './user-wallet/user-wallet';
import { AdminRoutingModule } from './admin-routing-module';

/** Admin wallet area (Rider_WalletService), mounted at /admin: one lazy chunk with all wallet screens and their shared pieces. */
@NgModule({
  declarations: [
    WalletScopeNote,
    WalletOverview,
    WalletUserWallet,
    WalletAgents,
    WalletJournals,
    WalletJournalDetail,
    WalletSystemAccounts,
    WalletReports,
    WalletReconciliation,
    WalletDepartmentFunding,
    WalletAlerts,
    WalletTreasuryScreen,
    WalletDisputes,
    WalletPeriodCloseScreen,
    WalletTeamMovement,
    WalletAccountEntries,
    WalletValueForm,
    WalletLabelPipe,
    WalletTonePipe,
    PersonNamePipe,
  ],
  imports: [SharedModule, SharedUiModule, AdminRoutingModule],
})
export class AdminModule {}
