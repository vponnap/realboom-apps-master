import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainAdminClassCommissions } from './class-commissions';

// The screen key and permission are set on the route that lazy-loads this module (see the parent routing module).
const routes: Routes = [{ path: '', component: TrainAdminClassCommissions }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminClassCommissionsRoutingModule {}
