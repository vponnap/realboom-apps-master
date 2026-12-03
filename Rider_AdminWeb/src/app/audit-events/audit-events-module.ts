import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { AuditEventsRoutingModule } from './audit-events-routing-module';
import { AuditEvents } from './audit-events';
import { AuditFilterBar } from './components/audit-filter-bar';
import { AuditEventDrawer } from './components/audit-event-drawer';

@NgModule({
  declarations: [AuditEvents, AuditFilterBar, AuditEventDrawer],
  imports: [SharedModule, AuditEventsRoutingModule],
})
export class AuditEventsModule {}
