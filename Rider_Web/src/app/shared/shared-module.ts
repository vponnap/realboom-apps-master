import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { firstValueFrom } from 'rxjs';
import { ImageCropperComponent } from 'ngx-image-cropper';
import {
  ROU_ADDRESS_INPUT_TEXTS,
  ROU_APP_DIALOG_TEXTS,
  ROU_COMMON_TABLE_TEXTS,
  ROU_IMAGE_CROP_DIALOG_TEXTS,
  ROU_IMAGE_CROPPER,
  ROU_IMAGE_CROPPER_COMPONENT,
  ROU_LANGUAGE_PROVIDER,
  ROU_LANGUAGE_SWITCHER_TEXTS,
  ROU_LOOKUP_TEXTS,
  ROU_PHONE_DEFAULT_COUNTRY,
  ROU_PHONE_NUMBER_INPUT_TEXTS,
  ROU_AMOUNT_DEFAULT_CURRENCY,
  ROU_LEGAL_PROFILE_TEXTS,
  ROU_AMOUNT_INPUT_TEXTS,
  ROU_SCREEN_HELP_TEXTS,
  ROU_TABLE_FOOTER_TEXTS,
  ROU_UPLOAD_TEXTS,
  RouImageCropDialog,
  RouImageCropDialogData,
  RouImageCropDialogResult,
  RouImageCropper,
  RouSharedLibModule,
} from 'rou-shared-lib';
import { TranslateModule } from '@ngx-translate/core';
import { environment } from '../../environments/environment';
import { MaterialModule } from './material-module';
import { IdleTimeoutDialog } from './dialogs/idle-timeout-dialog/idle-timeout-dialog';
import { LanguageService } from './services/language-service';
import { appDialogTexts } from './app-dialog-texts';
import { screenHelpTexts } from './screen-help-texts';
import { organizationCountrySetting, organizationCurrencySetting } from './organization-defaults';
import {
  addressInputTexts,
  commonTableTexts,
  imageCropDialogTexts,
  languageSwitcherTexts,
  lookupTexts,
  phoneNumberInputTexts,
  amountInputTexts,
  legalProfileTexts,
  tableFooterTexts,
  uploadTexts,
} from './rou-shared-lib-texts';

/** Signed-in user's id from the session AuthService persists -- default DMS ownerId. */
function storedUserId(): string | null {
  try {
    return JSON.parse(localStorage.getItem('user_data') || 'null')?.id ?? null;
  } catch {
    return null;
  }
}

/** rou-doc-upload's optional crop step, backed by the library's crop dialog (which renders this app's ngx-image-cropper). */
function imageCropperFactory(dialog: MatDialog): RouImageCropper {
  return (event, file, aspectRatio) =>
    firstValueFrom(
      dialog.open<RouImageCropDialog, RouImageCropDialogData, RouImageCropDialogResult | null>(RouImageCropDialog, {
        width: 'min(900px, 94vw)',
        maxWidth: '94vw',
        autoFocus: false,
        panelClass: 'doc-crop-dialog-panel',
        backdropClass: 'doc-crop-dialog-backdrop',
        data: { imageChangedEvent: event, fileName: file.name, aspectRatio },
      }).afterClosed(),
    ).then((result) => result?.finalImage ?? null);
}

@NgModule({
  declarations: [IdleTimeoutDialog],
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    MaterialModule,
    TranslateModule,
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
    // Every shared UI piece (page header, stat cards, table + footer, address / phone inputs,
    // language switcher, dialogs) comes from rou-shared-lib; screens use the rou-* selectors directly.
    RouSharedLibModule,
    // `| translate` pipe / [translate] directive for every feature module (root config is in AppModule).
    TranslateModule,
  ],
  providers: [
    // The library has no translation dependency: its words are provided here from this app's i18n files.
    { provide: ROU_APP_DIALOG_TEXTS, useFactory: appDialogTexts },
    { provide: ROU_SCREEN_HELP_TEXTS, useFactory: screenHelpTexts },
    { provide: ROU_COMMON_TABLE_TEXTS, useFactory: commonTableTexts },
    { provide: ROU_TABLE_FOOTER_TEXTS, useFactory: tableFooterTexts },
    { provide: ROU_UPLOAD_TEXTS, useFactory: uploadTexts },
    { provide: ROU_LOOKUP_TEXTS, useFactory: lookupTexts },
    { provide: ROU_ADDRESS_INPUT_TEXTS, useFactory: addressInputTexts },
    { provide: ROU_PHONE_NUMBER_INPUT_TEXTS, useFactory: phoneNumberInputTexts },
    { provide: ROU_PHONE_DEFAULT_COUNTRY, useFactory: organizationCountrySetting },
    { provide: ROU_AMOUNT_INPUT_TEXTS, useFactory: amountInputTexts },
    { provide: ROU_AMOUNT_DEFAULT_CURRENCY, useFactory: organizationCurrencySetting },
    { provide: ROU_LEGAL_PROFILE_TEXTS, useFactory: legalProfileTexts },
    { provide: ROU_LANGUAGE_SWITCHER_TEXTS, useFactory: languageSwitcherTexts },
    { provide: ROU_IMAGE_CROP_DIALOG_TEXTS, useFactory: imageCropDialogTexts },
    { provide: ROU_LANGUAGE_PROVIDER, useExisting: LanguageService },
    { provide: ROU_IMAGE_CROPPER_COMPONENT, useValue: ImageCropperComponent },
    { provide: ROU_IMAGE_CROPPER, useFactory: imageCropperFactory, deps: [MatDialog] },
  ],
})
export class SharedModule {}
