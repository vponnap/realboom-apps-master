import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { Finance } from './finance';
import { TransactionDetail } from './transaction-detail/transaction-detail';
import { TransactionInvoice } from './transaction-invoice/transaction-invoice';

// The list screen's key (admin.finance) is attached by withScreenKeys() where the route is mounted.
export const FINANCE_ROUTES: Routes = [
  { path: '', component: Finance },
  { path: 'transactions/:id', component: TransactionDetail, data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.financeTransactionDetail } },
  { path: 'transactions/:id/invoice', component: TransactionInvoice, data: { [SCREEN_KEY_ROUTE_DATA]: ADMIN_SUB_SCREEN_KEYS.financeTransactionInvoice } },
];

@NgModule({
  imports: [RouterModule.forChild(FINANCE_ROUTES)],
  exports: [RouterModule],
})
export class FinanceRoutingModule {}
