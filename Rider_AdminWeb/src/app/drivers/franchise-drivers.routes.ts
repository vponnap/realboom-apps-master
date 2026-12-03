import { Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { DriverOnboarding } from './driver-onboarding/driver-onboarding';
import { DRIVER_ONBOARDING_MODE_DATA, DRIVER_ONBOARDING_MODE_OWNER } from './driver-onboarding/driver-onboarding.constants';

/** franchise-drivers/onboard?franchiseId=...&franchiseCode=...: the onboarding page in owner mode. */
export const FRANCHISE_DRIVERS_ROUTES: Routes = [
  {
    path: 'onboard',
    component: DriverOnboarding,
    data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.franchiseDriversOnboard, [DRIVER_ONBOARDING_MODE_DATA]: DRIVER_ONBOARDING_MODE_OWNER },
  },
];
