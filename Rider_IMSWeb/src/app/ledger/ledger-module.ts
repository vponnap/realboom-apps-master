import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { LedgerRoutingModule } from './ledger-routing-module';
import { Ledger } from './ledger';
import { PostMovementDialog } from './post-movement-dialog/post-movement-dialog';

@NgModule({
  declarations: [Ledger, PostMovementDialog],
  imports: [SharedModule, LedgerRoutingModule],
})
export class LedgerModule {}
