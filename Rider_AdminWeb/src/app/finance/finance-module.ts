import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { FinanceRoutingModule } from './finance-routing-module';
import { Finance } from './finance';
import { TransactionDetail } from './transaction-detail/transaction-detail';
import { TransactionInvoice } from './transaction-invoice/transaction-invoice';

@NgModule({
  declarations: [Finance, TransactionDetail, TransactionInvoice],
  imports: [SharedModule, FinanceRoutingModule],
})
export class FinanceModule {}
