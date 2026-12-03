import { NgModule } from '@angular/core';
import { RouterModule } from '@angular/router';
import { DriverOnboardingModule } from './driver-onboarding/driver-onboarding-module';
import { FRANCHISE_DRIVERS_ROUTES } from './franchise-drivers.routes';

/** A franchise owner's driver screens (mounted at franchise-drivers by admin-feature-routes.ts). */
@NgModule({
  imports: [DriverOnboardingModule, RouterModule.forChild(FRANCHISE_DRIVERS_ROUTES)],
})
export class FranchiseDriversModule {}
