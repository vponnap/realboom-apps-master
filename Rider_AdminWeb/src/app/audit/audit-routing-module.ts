import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Audit } from './audit';

const routes: Routes = [
  { path: '', component: Audit },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class AuditRoutingModule {}
