import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Receiving } from './receiving';
import { ReceiptDetail } from './receipt-detail/receipt-detail';

const routes: Routes = [
  { path: '', component: Receiving },
  { path: ':id', component: ReceiptDetail },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ReceivingRoutingModule {}
