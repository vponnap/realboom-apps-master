import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminDashboard } from './dashboard';
import { TrainAdminDashboardRoutingModule } from './dashboard-routing-module';
import { TrendChart } from './trend-chart/trend-chart';

@NgModule({
  declarations: [TrainAdminDashboard, TrendChart],
  imports: [SharedModule, SharedUiModule, TrainAdminDashboardRoutingModule],
})
export class TrainAdminDashboardModule {}
