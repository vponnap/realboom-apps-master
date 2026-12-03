import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminAlerts } from './alerts';
import { TrainAdminAlertsRoutingModule } from './alerts-routing-module';

@NgModule({
  declarations: [TrainAdminAlerts],
  imports: [SharedModule, SharedUiModule, TrainAdminAlertsRoutingModule],
})
export class TrainAdminAlertsModule {}
