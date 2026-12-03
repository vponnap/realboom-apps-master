import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { Customers } from './customers';
import { CustomersRoutingModule } from './customers-routing-module';

@NgModule({
  declarations: [Customers],
  imports: [SharedModule, SharedUiModule, CustomersRoutingModule],
})
export class CustomersModule {}
