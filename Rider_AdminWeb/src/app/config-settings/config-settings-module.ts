import { NgModule } from '@angular/core';
import { ConfigSettingsAreaRoutingModule } from './config-settings-routing-module';

/** Shell of the settings & content area: only routes to the per-screen lazy modules in this folder. */
@NgModule({
  imports: [ConfigSettingsAreaRoutingModule],
})
export class ConfigSettingsAreaModule {}
