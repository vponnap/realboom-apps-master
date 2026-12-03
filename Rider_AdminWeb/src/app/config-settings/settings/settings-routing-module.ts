import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ADMIN_SUB_SCREEN_KEYS } from '../../shared/constants/screen-keys';
import { SettingsList } from './settings';
import { SettingDetailPage } from './setting-detail';

// The list's screen key and permission are set on the parent route that lazy-loads this module. The detail
// and history children carry their own screen keys.
const routes: Routes = [
  { path: '', component: SettingsList },
  { path: ':key/history', component: SettingDetailPage, data: { screenKey: ADMIN_SUB_SCREEN_KEYS.configSettingsHistory } },
  { path: ':key', component: SettingDetailPage, data: { screenKey: ADMIN_SUB_SCREEN_KEYS.configSettingsDetail } },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigSettingsRoutingModule {}
