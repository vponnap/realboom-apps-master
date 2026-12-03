import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { RmCases } from './rm-cases';

const routes: Routes = [{ path: '', component: RmCases }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class RmCasesRoutingModule {}
