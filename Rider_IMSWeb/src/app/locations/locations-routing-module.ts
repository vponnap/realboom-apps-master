import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Locations } from './locations';

const routes: Routes = [
  { path: '', component: Locations },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class LocationsRoutingModule {}
