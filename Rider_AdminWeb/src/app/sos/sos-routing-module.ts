import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Sos } from './sos';

// The screen key (admin.sos) is attached by withScreenKeys() where the route is mounted.
const routes: Routes = [{ path: '', component: Sos }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class SosRoutingModule {}
