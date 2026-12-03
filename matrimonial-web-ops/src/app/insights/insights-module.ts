import { NgModule } from '@angular/core';
import { ChartComponent } from 'ng-apexcharts';

import { SharedModule } from '../shared/shared-module';
import { Insights } from './insights';
import { InsightsRoutingModule } from './insights-routing-module';

/**
 * ApexCharts is imported here rather than in SharedModule so it stays inside this lazy chunk -
 * it is by far the heaviest dependency in the app and no other screen needs it, so nobody who
 * never opens Insights pays for it. Only the one standalone ChartComponent is pulled in rather
 * than all of NgApexchartsModule; apexcharts still emits its own server-rendering chunk, but
 * that sits behind a dynamic import inside the library and is never fetched in the browser.
 */
@NgModule({
  declarations: [Insights],
  imports: [SharedModule, InsightsRoutingModule, ChartComponent],
})
export class InsightsModule {}
