import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { AuditEvents } from './audit-events';

const routes: Routes = [{ path: '', component: AuditEvents }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class AuditEventsRoutingModule {}
