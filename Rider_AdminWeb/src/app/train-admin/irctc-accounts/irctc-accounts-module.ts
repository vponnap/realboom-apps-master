import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminIrctcAccounts } from './irctc-accounts';
import { TrainAdminIrctcAccountsRoutingModule } from './irctc-accounts-routing-module';

@NgModule({
  declarations: [TrainAdminIrctcAccounts],
  imports: [SharedModule, SharedUiModule, TrainAdminIrctcAccountsRoutingModule],
})
export class TrainAdminIrctcAccountsModule {}
