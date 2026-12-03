import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { AdminUsersRoutingModule } from './admin-users-routing-module';
import { AdminUsers } from './admin-users';
import { AdminUserDialog } from './admin-user-dialog/admin-user-dialog';

@NgModule({
  declarations: [AdminUsers, AdminUserDialog],
  imports: [SharedModule, AdminUsersRoutingModule],
})
export class AdminUsersModule {}
