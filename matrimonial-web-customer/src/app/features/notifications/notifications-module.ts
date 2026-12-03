import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { Notifications } from './notifications';
import { NOTIFICATIONS_SCREEN_KEY } from './notifications.constants';

const routes: Routes = [{ path: '', component: Notifications, data: { screenKey: NOTIFICATIONS_SCREEN_KEY } }];

/** The member's notification inbox. */
@NgModule({
  declarations: [Notifications],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class NotificationsModule {}
