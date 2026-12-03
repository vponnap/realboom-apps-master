import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { DRIVER_DETAIL_ID_PARAM } from './drivers.constants';
import { Drivers } from './drivers';
import { DriverDetailPage } from './driver-detail/driver-detail';
import { DriverOnboarding } from './driver-onboarding/driver-onboarding';

// 'onboard' is listed before ':id' so it is never read as a driver id.
const routes: Routes = [
  { path: '', component: Drivers },
  { path: 'onboard', component: DriverOnboarding, data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.driversOnboard } },
  { path: `:${DRIVER_DETAIL_ID_PARAM}`, component: DriverDetailPage, data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.driversDetail } },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class DriversRoutingModule {}
