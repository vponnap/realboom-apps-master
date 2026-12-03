import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Customers } from './customers';

// The screen key (admin.customers) is attached by withScreenKeys() where the route is mounted.
const routes: Routes = [{ path: '', component: Customers }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class CustomersRoutingModule {}
