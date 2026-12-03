import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminReports } from './reports';
import { TrainAdminReportsRoutingModule } from './reports-routing-module';

@NgModule({
  declarations: [TrainAdminReports],
  imports: [SharedModule, SharedUiModule, TrainAdminReportsRoutingModule],
})
export class TrainAdminReportsModule {}
