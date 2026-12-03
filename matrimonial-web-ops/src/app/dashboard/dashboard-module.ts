import { NgModule } from '@angular/core';

import { RouBriefing, RouChart, RouChartCard, RouDecisionList, RouKpiCard } from 'rou-shared-lib';
import { SharedModule } from '../shared/shared-module';
import { DashboardRoutingModule } from './dashboard-routing-module';
import { Dashboard } from './dashboard';

@NgModule({
  declarations: [Dashboard],
  // The chart components are standalone: ApexCharts is loaded with this screen, not with the rest of the app.
  imports: [SharedModule, RouBriefing, RouChart, RouChartCard, RouDecisionList, RouKpiCard, DashboardRoutingModule],
})
export class DashboardModule {}
