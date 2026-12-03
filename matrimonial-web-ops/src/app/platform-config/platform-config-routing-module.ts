import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { PlatformConfig } from './platform-config';

const routes: Routes = [{ path: '', component: PlatformConfig }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class PlatformConfigRoutingModule {}
