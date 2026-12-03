import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountInputTexts, RouCommonTableTexts, RouPhoneNumberInputTexts, RouTableFooterTexts, RouUploadTexts, rouUploadTextsFrom } from 'rou-shared-lib';

/** The words rou-shared-lib's `rou-common-table` shows, in the user's language (translation keys below). */
export function commonTableTexts(): RouCommonTableTexts {
  const t = inject(TranslateService);
  return {
    noRecords: () => t.instant('adminShared.commonTable.noRecords'),
    loadFailed: () => t.instant('adminShared.commonTable.loadFailed'),
    actions: () => t.instant('adminShared.commonTable.actions'),
    yes: () => t.instant('adminShared.commonTable.yes'),
    no: () => t.instant('adminShared.commonTable.no'),
  };
}

/** The words rou-shared-lib's `rou-table-footer` shows, in the user's language (translation keys below). */
export function tableFooterTexts(): RouTableFooterTexts {
  const t = inject(TranslateService);
  return {
    noResults: () => t.instant('adminShared.tableFooter.noResults'),
    showing: () => t.instant('adminShared.tableFooter.showing'),
    of: () => t.instant('adminShared.tableFooter.of'),
    rows: () => t.instant('adminShared.tableFooter.rows'),
    firstPage: () => t.instant('adminShared.tableFooter.firstPage'),
    previousPage: () => t.instant('adminShared.tableFooter.previousPage'),
    nextPage: () => t.instant('adminShared.tableFooter.nextPage'),
  };
}

/** The words rou-shared-lib's `rou-phone-number-input` shows, in the user's language (translation keys below). */
export function phoneNumberInputTexts(): RouPhoneNumberInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('adminShared.phoneNumberInput.label'),
    placeholder: () => t.instant('adminShared.phoneNumberInput.placeholder'),
    required: (label) => t.instant('adminShared.phoneNumberInput.required', { label }),
    invalid: () => t.instant('adminShared.phoneNumberInput.invalid'),
    countryLabel: () => t.instant('adminShared.phoneNumberInput.countryLabel'),
    searchPlaceholder: () => t.instant('adminShared.phoneNumberInput.searchPlaceholder'),
    noCountryFound: () => t.instant('adminShared.phoneNumberInput.noCountryFound'),
  };
}

/** Words of the shared amount field (label, placeholder, validation), from this app's i18n bundles. */
export function amountInputTexts(): RouAmountInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('adminShared.amountInput.label'),
    placeholder: () => t.instant('adminShared.amountInput.placeholder'),
    required: (label) => t.instant('adminShared.amountInput.required', { label }),
    invalid: () => t.instant('adminShared.amountInput.invalid'),
    min: (min) => t.instant('adminShared.amountInput.min', { min }),
    max: (max) => t.instant('adminShared.amountInput.max', { max }),
    currencyLabel: () => t.instant('adminShared.amountInput.currencyLabel'),
  };
}

/** The words rou-shared-lib's upload components (rou-file-drop, rou-doc-upload, rou-multi-doc-upload) show, read from `adminShared.upload.*`. */
export function uploadTexts(): RouUploadTexts {
  const t = inject(TranslateService);
  return rouUploadTextsFrom((key, params) => t.instant(key, params), 'adminShared.upload');
}
