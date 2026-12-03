import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { Reports } from './reports';
import { ReportsRoutingModule } from './reports-routing-module';

@NgModule({
  declarations: [Reports],
  imports: [SharedModule, ReportsRoutingModule],
})
export class ReportsModule {}
