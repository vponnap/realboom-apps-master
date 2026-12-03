import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ConfigFaqs } from './faqs';

// The screen key and permission (manage_content) are set on the route that lazy-loads this module.
const routes: Routes = [{ path: '', component: ConfigFaqs }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigFaqsRoutingModule {}
