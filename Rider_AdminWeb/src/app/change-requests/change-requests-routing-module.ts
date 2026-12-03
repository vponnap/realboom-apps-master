import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS } from '../shared/constants/screen-keys';
import { ChangeRequestsList } from './change-requests';
import { ChangeRequestDetail } from './change-request-detail';

// List and detail screens. Mounted at `change-requests`, guarded by
// `review_changes` in the app routing modules. Keep the screenKey data on each route.
const routes: Routes = [
  { path: '', component: ChangeRequestsList, data: { screenKey: ADMIN_SUB_SCREEN_KEYS.changeRequestsList } },
  { path: ':id', component: ChangeRequestDetail, data: { screenKey: ADMIN_SUB_SCREEN_KEYS.changeRequestsDetail } },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ChangeRequestsRoutingModule {}
