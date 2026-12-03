import { ModuleWithProviders, NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { OverlayModule } from '@angular/cdk/overlay';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialogModule } from '@angular/material/dialog';
import { MatDividerModule } from '@angular/material/divider';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { RouterModule } from '@angular/router';
import { ROU_CONFIG, RouSharedLibConfig } from './rou-common.config';
import { RouClose } from './rou-close/rou-close';
import { RouOpenFile } from './rou-open-file/rou-open-file';
import { RouFileDrop } from './rou-file-drop/rou-file-drop';
import { RouDocUpload } from './rou-doc-upload/rou-doc-upload';
import { RouMultiDocUpload } from './rou-multi-doc-upload/rou-multi-doc-upload';
import { RouCommonModel } from './rou-common-model/rou-common-model';
import { RouHasPrivilege } from './privilege/rou-has-privilege.directive';
import { RouToastHost } from './ui/rou-toast-host/rou-toast-host';
import { RouAppDialog } from './ui/rou-app-dialog/rou-app-dialog';
import { RouPageHeader } from './ui/rou-page-header/rou-page-header';
import { RouStatCards } from './ui/rou-stat-cards/rou-stat-cards';
import { RouCommonTable, RouCommonTableCell } from './ui/rou-common-table/rou-common-table';
import { RouAddressInput } from './ui/rou-address-input/rou-address-input';
import { RouPhoneNumberInput } from './ui/rou-phone-number-input/rou-phone-number-input';
import { RouAmountInput } from './ui/rou-amount-input/rou-amount-input';
import { RouLegalProfileForm } from './ui/rou-legal-profile/rou-legal-profile-form';
import { RouMoneyPipe } from './ui/rou-amount-input/rou-money.pipe';
import { RouLanguageSwitcher } from './ui/rou-language-switcher/rou-language-switcher';
import { RouImageCropDialog } from './ui/rou-image-crop-dialog/rou-image-crop-dialog';
import { RouTableFooter } from './ui/rou-table-footer/rou-table-footer';
import { RouOnboardingForm } from './ui/rou-onboarding-form/rou-onboarding-form';
import { RouSearchableOption, RouSearchableSelect } from './ui/rou-searchable-select/rou-searchable-select';
import { RouLookupDialog } from './ui/rou-lookup-dialog/rou-lookup-dialog';
import { RouScreenHelp } from './ui/rou-screen-help/rou-screen-help';
import { RouApplicationSelect } from './applications/rou-application-select/rou-application-select';
import { RouDatePipe } from './timezone/rou-date.pipe';
import { RouTimezoneBadge } from './timezone/rou-timezone-badge';

const COMPONENTS = [
  RouClose, RouOpenFile, RouFileDrop, RouDocUpload, RouMultiDocUpload, RouCommonModel, RouHasPrivilege, RouToastHost, RouAppDialog,
  RouPageHeader, RouStatCards, RouCommonTable, RouCommonTableCell, RouTableFooter, RouAddressInput, RouPhoneNumberInput, RouAmountInput, RouLegalProfileForm, RouMoneyPipe, RouLanguageSwitcher,
  RouImageCropDialog, RouLookupDialog, RouOnboardingForm, RouScreenHelp, RouApplicationSelect, RouSearchableSelect, RouSearchableOption,
];

/**
 * Rider reusable components -- ports of tou-angular-common's tou-doc-upload,
 * tou-multi-doc-upload, tou-common-model and tou-common-search, plus the shared UI pieces
 * (table + table footer, page header, stat cards, address / phone inputs, language switcher,
 * crop dialog, confirm / prompt / form dialog). The library has no translation dependency: each
 * component's words come from a `ROU_*_TEXTS` provider (English defaults otherwise).
 *
 * Import once with forRoot() (supplying the app's URLs and current-user lookup), then plain
 * RouSharedLibModule anywhere else the components are used.
 */
@NgModule({
  declarations: COMPONENTS,
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    OverlayModule,
    MatButtonModule,
    MatCheckboxModule,
    MatChipsModule,
    MatDialogModule,
    MatDividerModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatMenuModule,
    MatPaginatorModule,
    MatProgressSpinnerModule,
    MatSelectModule,
    MatTableModule,
    MatTooltipModule,
    MatAutocompleteModule,
    RouterModule,
    RouDatePipe,
    RouTimezoneBadge,
  ],
  // The standalone date pipe (`| rouDate`) and timezone badge come with the module so every screen that already imports
  // RouSharedLibModule (through the app's SharedModule) can use them.
  exports: [...COMPONENTS, RouDatePipe, RouTimezoneBadge],
})
export class RouSharedLibModule {
  static forRoot(config: RouSharedLibConfig): ModuleWithProviders<RouSharedLibModule> {
    return {
      ngModule: RouSharedLibModule,
      providers: [{ provide: ROU_CONFIG, useValue: config }],
    };
  }
}
