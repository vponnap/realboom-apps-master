import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { TrainBookingsRoutingModule } from './train-bookings-routing-module';
import { TrainBookings } from './train-bookings';

@NgModule({
  declarations: [TrainBookings],
  imports: [SharedModule, TrainBookingsRoutingModule],
})
export class TrainBookingsModule {}