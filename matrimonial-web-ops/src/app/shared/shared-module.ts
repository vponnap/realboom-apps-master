import { CommonModule } from '@angular/common';
import { NgModule } from '@angular/core';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import {
  ROU_APP_DIALOG_TEXTS,
  ROU_COMMON_TABLE_TEXTS,
  ROU_ONBOARDING_FORM_TEXTS,
  ROU_PHONE_DEFAULT_COUNTRY,
  ROU_PHONE_NUMBER_INPUT_TEXTS,
  ROU_AMOUNT_DEFAULT_CURRENCY,
  ROU_AMOUNT_INPUT_TEXTS,
  ROU_SEARCHABLE_SELECT_TEXTS,
  ROU_TABLE_FOOTER_TEXTS,
  RouSharedLibModule,
} from 'rou-shared-lib';

import { BarChart } from './components/bar-chart/bar-chart';
import { DonutChart } from './components/donut-chart/donut-chart';
import { amountInputTexts,
  appDialogTexts,
  commonTableTexts,
  onboardingFormTexts,
  phoneNumberInputTexts,
  searchableSelectTexts,
  tableFooterTexts,
} from './i18n/rou-shared-lib-texts';
import { environment } from '../../environments/environment';
import { MaterialModule } from './material-module';
import { SecureImage } from './components/secure-image/secure-image';
import { ScreenHelp } from './components/screen-help/screen-help';

const RE_EXPORTS = [CommonModule, FormsModule, ReactiveFormsModule, RouterModule, MaterialModule, RouSharedLibModule, TranslateModule];
const SHARED_COMPONENTS = [
  SecureImage,
  ScreenHelp,
  DonutChart,
  BarChart,
];

@NgModule({
  declarations: [...SHARED_COMPONENTS],
  imports: [...RE_EXPORTS],
  exports: [...RE_EXPORTS, ...SHARED_COMPONENTS],
  providers: [
    // The library has no translation dependency: its words are provided here from this app's i18n bundles.
    { provide: ROU_APP_DIALOG_TEXTS, useFactory: appDialogTexts },
    { provide: ROU_COMMON_TABLE_TEXTS, useFactory: commonTableTexts },
    { provide: ROU_TABLE_FOOTER_TEXTS, useFactory: tableFooterTexts },
    { provide: ROU_PHONE_NUMBER_INPUT_TEXTS, useFactory: phoneNumberInputTexts },
    { provide: ROU_PHONE_DEFAULT_COUNTRY, useValue: environment.defaultPhoneCountry },
    { provide: ROU_AMOUNT_INPUT_TEXTS, useFactory: amountInputTexts },
    { provide: ROU_AMOUNT_DEFAULT_CURRENCY, useValue: environment.defaultCurrency },
    { provide: ROU_ONBOARDING_FORM_TEXTS, useFactory: onboardingFormTexts },
    { provide: ROU_SEARCHABLE_SELECT_TEXTS, useFactory: searchableSelectTexts },
  ],
})
export class SharedModule {}
