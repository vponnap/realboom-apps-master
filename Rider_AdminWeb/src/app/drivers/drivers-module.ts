import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { DriversRoutingModule } from './drivers-routing-module';
import { Drivers } from './drivers';
import { DriverDetailPage } from './driver-detail/driver-detail';
import { DriverOnboardingModule } from './driver-onboarding/driver-onboarding-module';
import { DriverReviewDialog } from './driver-review-dialog/driver-review-dialog';

@NgModule({
  declarations: [Drivers, DriverDetailPage, DriverReviewDialog],
  imports: [SharedModule, SharedUiModule, DriverOnboardingModule, DriversRoutingModule],
})
export class DriversModule {}
