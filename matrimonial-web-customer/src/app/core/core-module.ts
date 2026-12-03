import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslateModule } from '@ngx-translate/core';
import {
  ROU_APP_DIALOG_TEXTS,
  ROU_COMMON_TABLE_TEXTS,
  ROU_LANGUAGE_PROVIDER,
  ROU_LANGUAGE_SWITCHER_TEXTS,
  ROU_PHONE_DEFAULT_COUNTRY,
  ROU_PHONE_NUMBER_INPUT_TEXTS,
  ROU_REFERENCE_FETCHER,
  ROU_SCREEN_HELP_TEXTS,
  ROU_SEARCHABLE_SELECT_TEXTS,
  ROU_TABLE_FOOTER_TEXTS,
  ROU_UPLOAD_TEXTS,
  RouMaterialModule,
  RouSharedLibModule,
} from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import { IdleTimeoutDialog } from './dialogs/idle-timeout-dialog/idle-timeout-dialog';
import {
  appDialogTexts,
  commonTableTexts,
  languageSwitcherTexts,
  phoneNumberInputTexts,
  searchableSelectTexts,
  tableFooterTexts,
  uploadTexts,
} from './rou-shared-lib-texts';
import { referenceFetcher } from './reference-options.fetcher';
import { screenHelpTexts } from './screen-help-texts';
import { LanguageService } from './services/language.service';
import { currentUserId } from './utils/current-user-id';

/**
 * App-wide singletons, imported once by AppModule: rou-shared-lib's root configuration (every API goes through the
 * gateway, so the admin base is the gateway too), its texts from this app's i18n files, and the idle dialog.
 * Feature modules import SharedModule, not this.
 */
@NgModule({
  declarations: [IdleTimeoutDialog],
  imports: [
    CommonModule,
    TranslateModule,
    RouMaterialModule,
    RouSharedLibModule.forRoot({
      gatewayUrl: environment.gatewayUrl,
      adminApiUrl: environment.gatewayUrl,
      currentUserId,
    }),
  ],
  exports: [RouSharedLibModule, TranslateModule],
  providers: [
    { provide: ROU_APP_DIALOG_TEXTS, useFactory: appDialogTexts },
    { provide: ROU_COMMON_TABLE_TEXTS, useFactory: commonTableTexts },
    { provide: ROU_TABLE_FOOTER_TEXTS, useFactory: tableFooterTexts },
    { provide: ROU_UPLOAD_TEXTS, useFactory: uploadTexts },
    { provide: ROU_PHONE_NUMBER_INPUT_TEXTS, useFactory: phoneNumberInputTexts },
    { provide: ROU_SEARCHABLE_SELECT_TEXTS, useFactory: searchableSelectTexts },
    { provide: ROU_REFERENCE_FETCHER, useFactory: referenceFetcher },
    { provide: ROU_SCREEN_HELP_TEXTS, useFactory: screenHelpTexts },
    { provide: ROU_PHONE_DEFAULT_COUNTRY, useValue: environment.defaultPhoneCountry },
    { provide: ROU_LANGUAGE_SWITCHER_TEXTS, useFactory: languageSwitcherTexts },
    { provide: ROU_LANGUAGE_PROVIDER, useExisting: LanguageService },
  ],
})
export class CoreModule {}
