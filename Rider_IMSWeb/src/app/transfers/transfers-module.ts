import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { TransfersRoutingModule } from './transfers-routing-module';
import { Transfers } from './transfers';
import { TransferDetail } from './transfer-detail/transfer-detail';

@NgModule({
  declarations: [Transfers, TransferDetail],
  imports: [SharedModule, TransfersRoutingModule],
})
export class TransfersModule {}
