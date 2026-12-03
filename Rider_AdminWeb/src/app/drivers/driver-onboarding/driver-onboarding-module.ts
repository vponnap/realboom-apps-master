import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { DriverOnboarding } from './driver-onboarding';

/**
 * The driver onboarding page on its own, so both the staff route (drivers/onboard) and the franchise owner's route
 * (franchise-drivers/onboard) can mount it without one loading the other's routes.
 */
@NgModule({
  declarations: [DriverOnboarding],
  imports: [SharedModule, SharedUiModule],
  exports: [DriverOnboarding],
})
export class DriverOnboardingModule {}
