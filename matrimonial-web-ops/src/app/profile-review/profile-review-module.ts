import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { ProfileDetailDialog } from './profile-detail-dialog/profile-detail-dialog';
import { ProfileReview } from './profile-review';
import { ProfileReviewRoutingModule } from './profile-review-routing-module';

@NgModule({
  declarations: [ProfileReview, ProfileDetailDialog],
  imports: [SharedModule, ProfileReviewRoutingModule],
})
export class ProfileReviewModule {}
