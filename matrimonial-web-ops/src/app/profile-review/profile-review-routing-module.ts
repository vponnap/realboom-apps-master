import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { ProfileReview } from './profile-review';

const routes: Routes = [{ path: '', component: ProfileReview }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ProfileReviewRoutingModule {}
