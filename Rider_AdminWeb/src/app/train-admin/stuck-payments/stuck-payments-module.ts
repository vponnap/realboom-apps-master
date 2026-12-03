import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminStuckPaymentsRoutingModule } from './stuck-payments-routing-module';
import { TrainAdminStuckPayments } from './stuck-payments';

@NgModule({
  declarations: [TrainAdminStuckPayments],
  imports: [SharedModule, SharedUiModule, TrainAdminStuckPaymentsRoutingModule],
})
export class TrainAdminStuckPaymentsModule {}
