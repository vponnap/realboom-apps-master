import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminReconciliationRoutingModule } from './reconciliation-routing-module';
import { TrainAdminReconciliation } from './reconciliation';

@NgModule({
  declarations: [TrainAdminReconciliation],
  imports: [SharedModule, SharedUiModule, TrainAdminReconciliationRoutingModule],
})
export class TrainAdminReconciliationModule {}
