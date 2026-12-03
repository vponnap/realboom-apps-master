import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { AuditRoutingModule } from './audit-routing-module';
import { Audit } from './audit';

@NgModule({
  declarations: [Audit],
  imports: [SharedModule, SharedUiModule, AuditRoutingModule],
})
export class AuditModule {}
