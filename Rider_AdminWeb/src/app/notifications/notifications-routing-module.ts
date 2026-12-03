import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { Notifications } from './notifications';
import { InApp } from './in-app/in-app';

// The list screen's key (admin.notifications) is attached by withScreenKeys() where the route is mounted.
export const NOTIFICATIONS_ROUTES: Routes = [
  { path: '', component: Notifications },
  { path: 'in-app', component: InApp, data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.notificationsInApp } },
];

@NgModule({
  imports: [RouterModule.forChild(NOTIFICATIONS_ROUTES)],
  exports: [RouterModule],
})
export class NotificationsRoutingModule {}
