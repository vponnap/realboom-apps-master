import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminRefundsRoutingModule } from './refunds-routing-module';
import { TrainAdminRefunds } from './refunds';

@NgModule({
  declarations: [TrainAdminRefunds],
  imports: [SharedModule, SharedUiModule, TrainAdminRefundsRoutingModule],
})
export class TrainAdminRefundsModule {}
