import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { Settings } from './settings';
import { SettingsRoutingModule } from './settings-routing-module';

@NgModule({
  declarations: [Settings],
  imports: [SharedModule, SettingsRoutingModule],
})
export class SettingsModule {}
