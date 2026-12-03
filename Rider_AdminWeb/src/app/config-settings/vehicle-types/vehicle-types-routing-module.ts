import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ConfigVehicleTypes } from './vehicle-types';

// The screen key and permission (view_vehicle_types) are set on the route that lazy-loads this module.
const routes: Routes = [{ path: '', component: ConfigVehicleTypes }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigVehicleTypesRoutingModule {}
