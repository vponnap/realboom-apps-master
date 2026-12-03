import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminPnr } from './pnr';
import { TrainAdminPnrRoutingModule } from './pnr-routing-module';

@NgModule({
  declarations: [TrainAdminPnr],
  imports: [SharedModule, SharedUiModule, TrainAdminPnrRoutingModule],
})
export class TrainAdminPnrModule {}
