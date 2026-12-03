import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { ScheduledCabsRoutingModule } from './scheduled-cabs-routing-module';
import { ScheduledCabsComponent } from './scheduled-cabs.component';

@NgModule({
  declarations: [ScheduledCabsComponent],
  imports: [SharedModule, ScheduledCabsRoutingModule],
})
export class ScheduledCabsModule {}
