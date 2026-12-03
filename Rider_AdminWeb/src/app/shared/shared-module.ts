import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { RouSharedLibModule } from 'rou-shared-lib';
import { TranslateModule } from '@ngx-translate/core';
import { environment } from '../../environments/environment';
import { MaterialModule } from './material-module';
import { Layout } from '../layout/layout';
import { ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_INPUT_TEXTS, ROU_APP_DIALOG_TEXTS, ROU_COMMON_TABLE_TEXTS, ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_NUMBER_INPUT_TEXTS, ROU_SCREEN_HELP_TEXTS, ROU_TABLE_FOOTER_TEXTS, ROU_UPLOAD_TEXTS, rouOrganizationCountry, rouOrganizationCurrency } from 'rou-shared-lib';
import { appDialogTexts } from './app-dialog-texts';
import { screenHelpTexts } from './screen-help-texts';
import { amountInputTexts, commonTableTexts, phoneNumberInputTexts, tableFooterTexts, uploadTexts } from './table-texts';
// import { Header } from '../layout/header/header';
// import { Sidebar } from '../layout/sidebar/sidebar';

/** Signed-in user's id from the session AuthService persists -- default DMS ownerId. */
function storedUserId(): string | null {
  try {
    return JSON.parse(localStorage.getItem('user_data') || 'null')?.id ?? null;
  } catch {
    return null;
  }
}

// Layout/Header/Sidebar moved here (from AppModule) so both AppModule (standalone dev-server
// use) and AdminRemoteEntryModule (native-federation remote, loaded by Rider_Web) can import
// SharedModule and use them without Angular's NG6007 "declared by more than one NgModule"
// compile error -- ngtsc requires exactly one owning NgModule per component across the whole
// compiled program, even though AppModule and AdminRemoteEntryModule are never bootstrapped
// together at runtime (see admin-remote-entry-module.ts's own comment for that distinction).
@NgModule({
  providers: [
    { provide: ROU_APP_DIALOG_TEXTS, useFactory: appDialogTexts },
    { provide: ROU_SCREEN_HELP_TEXTS, useFactory: screenHelpTexts },
    { provide: ROU_COMMON_TABLE_TEXTS, useFactory: commonTableTexts },
    { provide: ROU_TABLE_FOOTER_TEXTS, useFactory: tableFooterTexts },
    { provide: ROU_UPLOAD_TEXTS, useFactory: uploadTexts },
    { provide: ROU_PHONE_NUMBER_INPUT_TEXTS, useFactory: phoneNumberInputTexts },
    { provide: ROU_AMOUNT_INPUT_TEXTS, useFactory: amountInputTexts },
    // Money and phone defaults follow the current organization (read from UAM once), else this deployment's defaults.
    { provide: ROU_AMOUNT_DEFAULT_CURRENCY, useFactory: rouOrganizationCurrency(environment.defaultCurrency) },
    { provide: ROU_PHONE_DEFAULT_COUNTRY, useFactory: rouOrganizationCountry(environment.defaultPhoneCountry) },
  ],
  declarations: [
    Layout,
    // Header,
    // Sidebar,
  ],
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    MaterialModule,
    // `| translate` pipe for every feature module. Plain TranslateModule (no forRoot): the
    // TranslateService comes from the root injector -- AppModule's forRoot when standalone,
    // Rider_Web's when federated.
    TranslateModule,
    // rou-shared-lib (no image cropper bundled here, so rou-doc-upload's enableCrop is a no-op).
    RouSharedLibModule.forRoot({
      gatewayUrl: environment.gatewayUrl,
      adminApiUrl: environment.adminApiUrl,
      currentUserId: storedUserId,
    }),
  ],
  exports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    MaterialModule,
    RouSharedLibModule,
    TranslateModule,
    Layout,
    // Header,
    // Sidebar,
  ],
})
export class SharedModule {}
