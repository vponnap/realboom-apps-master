import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminBookingsRoutingModule } from './bookings-routing-module';
import { TrainAdminBookings } from './bookings';
import { TrainAdminBookingDrawer } from './booking-drawer';

@NgModule({
  declarations: [TrainAdminBookings, TrainAdminBookingDrawer],
  imports: [SharedModule, SharedUiModule, TrainAdminBookingsRoutingModule],
})
export class TrainAdminBookingsModule {}
