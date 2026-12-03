import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { NotificationsRoutingModule } from './notifications-routing-module';
import { Notifications } from './notifications';
import { BroadcastDialog } from './broadcast-dialog/broadcast-dialog';
import { InApp } from './in-app/in-app';

@NgModule({
  declarations: [Notifications, BroadcastDialog, InApp],
  imports: [SharedModule, NotificationsRoutingModule],
})
export class NotificationsModule {}
