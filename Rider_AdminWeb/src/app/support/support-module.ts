import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SupportRoutingModule } from './support-routing-module';
import { Support } from './support';
import { TicketDetailDialog } from './ticket-detail-dialog/ticket-detail-dialog';

@NgModule({
  declarations: [Support, TicketDetailDialog],
  imports: [SharedModule, SupportRoutingModule],
})
export class SupportModule {}
