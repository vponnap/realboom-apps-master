import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainAdminIrctcAccounts } from './irctc-accounts';

// The screen key and permission are set on the route that lazy-loads this module (see the parent routing module).
const routes: Routes = [{ path: '', component: TrainAdminIrctcAccounts }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminIrctcAccountsRoutingModule {}
