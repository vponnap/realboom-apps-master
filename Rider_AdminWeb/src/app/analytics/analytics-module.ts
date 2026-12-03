import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { AnalyticsRoutingModule } from './analytics-routing-module';
import { Analytics } from './analytics';

@NgModule({
  declarations: [Analytics],
  imports: [SharedModule, AnalyticsRoutingModule],
})
export class AnalyticsModule {}
