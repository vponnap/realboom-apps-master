import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { AccountSettings } from './account/account-settings';
import { PartnerPreferences } from './preferences/partner-preferences';
import { SETTINGS_SCREEN_KEYS } from './settings.constants';

const routes: Routes = [
  { path: '', component: AccountSettings, data: { screenKey: SETTINGS_SCREEN_KEYS.account } },
  { path: 'preferences', component: PartnerPreferences, data: { screenKey: SETTINGS_SCREEN_KEYS.preferences } },
];

/** The member's settings: account and verification, notification choices, partner preferences, security. */
@NgModule({
  declarations: [AccountSettings, PartnerPreferences],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class SettingsModule {}
