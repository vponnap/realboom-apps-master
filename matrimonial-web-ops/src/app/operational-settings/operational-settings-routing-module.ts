import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { OperationalSettingsPage } from './operational-settings';

const routes: Routes = [{ path: '', component: OperationalSettingsPage }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class OperationalSettingsRoutingModule {}
