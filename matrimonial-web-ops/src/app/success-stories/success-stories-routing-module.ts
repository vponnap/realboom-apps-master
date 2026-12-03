import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SuccessStories } from './success-stories';

const routes: Routes = [{ path: '', component: SuccessStories }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class SuccessStoriesRoutingModule {}
