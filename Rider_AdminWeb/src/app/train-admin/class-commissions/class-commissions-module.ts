import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminClassCommissions } from './class-commissions';
import { TrainAdminClassCommissionsRoutingModule } from './class-commissions-routing-module';

@NgModule({
  declarations: [TrainAdminClassCommissions],
  imports: [SharedModule, SharedUiModule, TrainAdminClassCommissionsRoutingModule],
})
export class TrainAdminClassCommissionsModule {}
