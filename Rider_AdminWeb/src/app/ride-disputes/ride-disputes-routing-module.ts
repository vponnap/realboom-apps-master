import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { RideDisputes } from './ride-disputes';

// The screen key (operations.ride-disputes) is attached by withScreenKeys() where the route is mounted.
const routes: Routes = [{ path: '', component: RideDisputes }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class RideDisputesRoutingModule {}
