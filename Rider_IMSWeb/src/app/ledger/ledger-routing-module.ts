import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Ledger } from './ledger';

const routes: Routes = [
  { path: '', component: Ledger },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class LedgerRoutingModule {}
