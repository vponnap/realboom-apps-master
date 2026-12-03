import { NgModule } from '@angular/core';
import { TrainAdminRoutingModule } from './train-admin-routing-module';

/** Shell of the train operations area: only routes to the per-screen lazy modules in this folder. */
@NgModule({
  imports: [TrainAdminRoutingModule],
})
export class TrainAdminModule {}
