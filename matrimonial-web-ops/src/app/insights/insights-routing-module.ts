import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { Insights } from './insights';

const routes: Routes = [{ path: '', component: Insights }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class InsightsRoutingModule {}
