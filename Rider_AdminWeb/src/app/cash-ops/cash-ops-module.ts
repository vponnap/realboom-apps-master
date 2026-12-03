import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { CashOpsRoutingModule } from './cash-ops-routing-module';
import { DriverPayoutsScreen } from './screens/driver-payouts';
import { OfflineHandoverScreen } from './screens/offline-handover';
import { LedgerCheckScreen } from './screens/ledger-check';

/** Cash operations: driver payout requests (Rider_DriverEarningsService) and offline sales cash handovers (Rider_WalletService). */
@NgModule({
  declarations: [DriverPayoutsScreen, OfflineHandoverScreen, LedgerCheckScreen],
  imports: [SharedModule, SharedUiModule, CashOpsRoutingModule],
})
export class CashOpsModule {}
