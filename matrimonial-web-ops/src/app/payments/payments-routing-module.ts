import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { Payments } from './payments';

const routes: Routes = [{ path: '', component: Payments }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class PaymentsRoutingModule {}
