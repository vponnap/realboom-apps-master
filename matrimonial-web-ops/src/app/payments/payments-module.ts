import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { Payments } from './payments';
import { PaymentsRoutingModule } from './payments-routing-module';

@NgModule({
  declarations: [Payments],
  imports: [SharedModule, PaymentsRoutingModule],
})
export class PaymentsModule {}
