import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminTravelUsers } from './travel-users';
import { TrainAdminTravelUsersRoutingModule } from './travel-users-routing-module';

@NgModule({
  declarations: [TrainAdminTravelUsers],
  imports: [SharedModule, SharedUiModule, TrainAdminTravelUsersRoutingModule],
})
export class TrainAdminTravelUsersModule {}
