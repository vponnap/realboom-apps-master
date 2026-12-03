import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { RmCases } from './rm-cases';
import { RmCasesRoutingModule } from './rm-cases-routing-module';
import { RmNotesDialog } from './rm-notes-dialog/rm-notes-dialog';

@NgModule({
  declarations: [RmCases, RmNotesDialog],
  imports: [SharedModule, RmCasesRoutingModule],
})
export class RmCasesModule {}
