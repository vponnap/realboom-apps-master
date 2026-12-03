import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainAdminAlerts } from './alerts';

// The screen key and permission are set on the route that lazy-loads this module (train-admin-routing-module).
const routes: Routes = [{ path: '', component: TrainAdminAlerts }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminAlertsRoutingModule {}
