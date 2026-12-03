import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ConfigCities } from './cities';

// The screen key and permission (system_config) are set on the route that lazy-loads this module.
const routes: Routes = [{ path: '', component: ConfigCities }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigCitiesRoutingModule {}
