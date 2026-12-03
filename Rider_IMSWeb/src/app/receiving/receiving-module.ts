import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { ReceivingRoutingModule } from './receiving-routing-module';
import { Receiving } from './receiving';
import { ReceiptDetail } from './receipt-detail/receipt-detail';

@NgModule({
  declarations: [Receiving, ReceiptDetail],
  imports: [SharedModule, ReceivingRoutingModule],
})
export class ReceivingModule {}
