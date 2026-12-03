import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { FleetMap } from './fleet-map';

// The screen key (admin.fleet-map) is attached by withScreenKeys() where the route is mounted.
const routes: Routes = [{ path: '', component: FleetMap }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class FleetMapRoutingModule {}
