import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { StationQueueRoutingModule } from './station-queue-routing-module';
import { StationQueueComponent } from './station-queue.component';

@NgModule({
  declarations: [StationQueueComponent],
  imports: [SharedModule, StationQueueRoutingModule],
})
export class StationQueueModule {}
