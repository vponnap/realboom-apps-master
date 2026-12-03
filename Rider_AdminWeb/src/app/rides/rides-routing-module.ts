import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { RIDE_DETAIL_ID_PARAM } from './rides.constants';
import { Rides } from './rides';
import { RideDetailPage } from './ride-detail/ride-detail';

const routes: Routes = [
  { path: '', component: Rides },
  {
    path: `:${RIDE_DETAIL_ID_PARAM}`,
    component: RideDetailPage,
    data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.ridesDetail },
  },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class RidesRoutingModule {}
