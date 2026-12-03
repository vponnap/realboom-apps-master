import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { PaymentHistory } from './payments/payment-history';
import { Plans } from './plans/plans';
import { STORE_SCREEN_KEYS } from './store.constants';

const routes: Routes = [
  { path: 'plans', component: Plans, data: { screenKey: STORE_SCREEN_KEYS.plans } },
  { path: 'payments', component: PaymentHistory, data: { screenKey: STORE_SCREEN_KEYS.payments } },
];

/** Membership plans, buying one, and the payment history. Mounted at the top level (plans, payments). */
@NgModule({
  declarations: [Plans, PaymentHistory],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class StoreModule {}
