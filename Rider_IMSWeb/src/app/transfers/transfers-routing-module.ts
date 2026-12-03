import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Transfers } from './transfers';
import { TransferDetail } from './transfer-detail/transfer-detail';

const routes: Routes = [
  { path: '', component: Transfers },
  { path: ':id', component: TransferDetail },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TransfersRoutingModule {}
