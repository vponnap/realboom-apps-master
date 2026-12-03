import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminVikalp } from './vikalp';
import { TrainAdminVikalpRoutingModule } from './vikalp-routing-module';

@NgModule({
  declarations: [TrainAdminVikalp],
  imports: [SharedModule, SharedUiModule, TrainAdminVikalpRoutingModule],
})
export class TrainAdminVikalpModule {}
