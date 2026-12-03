import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { AuditLogPage } from './audit-log';
import { AuditLogRoutingModule } from './audit-log-routing-module';

@NgModule({
  declarations: [AuditLogPage],
  imports: [SharedModule, AuditLogRoutingModule],
})
export class AuditLogModule {}
