import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { LocationsRoutingModule } from './locations-routing-module';
import { Locations } from './locations';
import { LocationFormDialog } from './location-form-dialog/location-form-dialog';

@NgModule({
  declarations: [Locations, LocationFormDialog],
  imports: [SharedModule, LocationsRoutingModule],
})
export class LocationsModule {}
