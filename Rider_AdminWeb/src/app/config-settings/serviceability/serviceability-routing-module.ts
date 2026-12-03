import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ConfigServiceability } from './serviceability';

// The screen key (config.serviceability) and permission (view_serviceability) are set on the route that lazy-loads this module.
const routes: Routes = [{ path: '', component: ConfigServiceability }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigServiceabilityRoutingModule {}
