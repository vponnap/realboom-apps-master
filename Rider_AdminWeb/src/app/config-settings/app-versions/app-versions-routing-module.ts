import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ConfigAppVersions } from './app-versions';

// The screen key and permission (manage_content) are set on the route that lazy-loads this module.
const routes: Routes = [{ path: '', component: ConfigAppVersions }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigAppVersionsRoutingModule {}
