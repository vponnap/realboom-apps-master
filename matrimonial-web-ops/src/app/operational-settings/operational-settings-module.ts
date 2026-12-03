import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { OperationalSettingsRoutingModule } from './operational-settings-routing-module';
import { OperationalSettingsPage } from './operational-settings';

@NgModule({
  declarations: [OperationalSettingsPage],
  imports: [SharedModule, OperationalSettingsRoutingModule],
})
export class OperationalSettingsModule {}
