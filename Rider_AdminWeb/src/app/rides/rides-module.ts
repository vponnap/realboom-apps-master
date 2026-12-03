import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { RidesRoutingModule } from './rides-routing-module';
import { Rides } from './rides';
import { RideDetailPage } from './ride-detail/ride-detail';

@NgModule({
  declarations: [Rides, RideDetailPage],
  imports: [SharedModule, SharedUiModule, RidesRoutingModule],
})
export class RidesModule {}
