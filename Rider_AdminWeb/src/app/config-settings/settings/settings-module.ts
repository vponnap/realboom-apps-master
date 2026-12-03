import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigSettingsRoutingModule } from './settings-routing-module';
import { SettingsList } from './settings';
import { SettingDetailPage } from './setting-detail';

/** Settings catalog (list) and one setting (detail + history). */
@NgModule({
  declarations: [SettingsList, SettingDetailPage],
  imports: [SharedModule, SharedUiModule, ConfigSettingsRoutingModule],
})
export class ConfigSettingsModule {}
