import { NgModule, inject } from '@angular/core';
import { RemoteTranslationsService } from '../../shared/services/remote-translations-service';
import { RouterModule } from '@angular/router';
import { DriverOnboarding } from './driver-onboarding';
import { DriverOnboardingModule } from './driver-onboarding-module';

/** Public entry point for the draft a franchise owner or organization administrator shares with a driver. */
@NgModule({
  imports: [DriverOnboardingModule, RouterModule.forChild([
    { path: '', component: DriverOnboarding, data: { onboardingMode: 'public' } },
  ])],
})
export class PublicDriverOnboardingModule {
  constructor() { inject(RemoteTranslationsService).start(); }
}
