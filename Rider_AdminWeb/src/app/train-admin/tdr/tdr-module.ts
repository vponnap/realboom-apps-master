import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminTdr } from './tdr';
import { TrainAdminTdrRoutingModule } from './tdr-routing-module';

@NgModule({
  declarations: [TrainAdminTdr],
  imports: [SharedModule, SharedUiModule, TrainAdminTdrRoutingModule],
})
export class TrainAdminTdrModule {}
