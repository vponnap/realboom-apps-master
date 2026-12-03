import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { FleetRoutingModule } from './fleet-routing-module';
import { Fleet } from './fleet';
import { VehicleCreateDialog } from './vehicle-create-dialog/vehicle-create-dialog';
import { VehicleDetailDialog } from './vehicle-detail-dialog/vehicle-detail-dialog';

@NgModule({
  declarations: [Fleet, VehicleCreateDialog, VehicleDetailDialog],
  imports: [SharedModule, FleetRoutingModule],
})
export class FleetModule {}
