import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainBookings } from './train-bookings';

const routes: Routes = [
  { path: '', component: TrainBookings },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainBookingsRoutingModule {}