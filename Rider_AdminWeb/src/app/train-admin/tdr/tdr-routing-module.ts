import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainAdminTdr } from './tdr';

// The screen key and permission are set on the route that lazy-loads this module (see the parent routing module).
const routes: Routes = [{ path: '', component: TrainAdminTdr }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminTdrRoutingModule {}
