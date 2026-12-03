import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import {
  RouAppDialogTexts,
  RouCommonTableTexts,
  RouLanguageSwitcherTexts,
  RouPhoneNumberInputTexts,
  RouSearchableSelectTexts,
  RouTableFooterTexts,
  RouUploadTexts,
  rouUploadTextsFrom,
} from 'rou-shared-lib';

/**
 * The words rou-shared-lib's UI components show, in the user's language (ported from Rider_Web
 * shared/rou-shared-lib-texts.ts and app-dialog-texts.ts). The library has no translation dependency, so each
 * `ROU_*_TEXTS` token is provided through one of these factories; every member is called when needed, so a
 * language switch is picked up.
 */
export function appDialogTexts(): RouAppDialogTexts {
  const t = inject(TranslateService);
  return {
    required: (label) => t.instant('customerApp.shared.appDialog.fieldRequired', { label }),
    invalidNumber: (label) => t.instant('customerApp.shared.appDialog.invalidNumber', { label }),
    min: (label, min) => t.instant('customerApp.shared.appDialog.min', { label, min }),
    max: (label, max) => t.instant('customerApp.shared.appDialog.max', { label, max }),
    cancel: () => t.instant('customerApp.shared.appDialog.defaultCancel'),
    confirm: () => t.instant('customerApp.shared.appDialog.defaultConfirm'),
    working: () => t.instant('customerApp.shared.appDialog.defaultLoading'),
  };
}

export function commonTableTexts(): RouCommonTableTexts {
  const t = inject(TranslateService);
  return {
    noRecords: () => t.instant('customerApp.shared.commonTable.noRecords'),
    loadFailed: () => t.instant('customerApp.shared.commonTable.loadFailed'),
    actions: () => t.instant('customerApp.shared.commonTable.actions'),
    yes: () => t.instant('customerApp.shared.commonTable.yes'),
    no: () => t.instant('customerApp.shared.commonTable.no'),
  };
}

export function tableFooterTexts(): RouTableFooterTexts {
  const t = inject(TranslateService);
  return {
    noResults: () => t.instant('customerApp.shared.tableFooter.noResults'),
    showing: () => t.instant('customerApp.shared.tableFooter.showing'),
    of: () => t.instant('customerApp.shared.tableFooter.of'),
    rows: () => t.instant('customerApp.shared.tableFooter.rows'),
    firstPage: () => t.instant('customerApp.shared.tableFooter.firstPage'),
    previousPage: () => t.instant('customerApp.shared.tableFooter.previousPage'),
    nextPage: () => t.instant('customerApp.shared.tableFooter.nextPage'),
  };
}

export function phoneNumberInputTexts(): RouPhoneNumberInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('customerApp.shared.phoneNumberInput.label'),
    placeholder: () => t.instant('customerApp.shared.phoneNumberInput.placeholder'),
    required: (label) => t.instant('customerApp.shared.phoneNumberInput.required', { label }),
    invalid: () => t.instant('customerApp.shared.phoneNumberInput.invalid'),
    countryLabel: () => t.instant('customerApp.shared.phoneNumberInput.countryLabel'),
    searchPlaceholder: () => t.instant('customerApp.shared.phoneNumberInput.searchPlaceholder'),
    noCountryFound: () => t.instant('customerApp.shared.phoneNumberInput.noCountryFound'),
  };
}

export function languageSwitcherTexts(): RouLanguageSwitcherTexts {
  const t = inject(TranslateService);
  return {
    change: () => t.instant('customerApp.language.change'),
    label: () => t.instant('customerApp.language.label'),
  };
}

export function searchableSelectTexts(): RouSearchableSelectTexts {
  const t = inject(TranslateService);
  const ns = 'customerApp.shared.searchableSelect';
  return {
    placeholder: () => t.instant(ns + '.placeholder'),
    other: () => t.instant(ns + '.other'),
    otherPlaceholder: () => t.instant(ns + '.otherPlaceholder'),
    backToList: () => t.instant(ns + '.backToList'),
    clear: () => t.instant(ns + '.clear'),
    noMatch: (typed) => t.instant(ns + '.noMatch', { typed }),
    loading: () => t.instant(ns + '.loading'),
    optionsUnavailable: () => t.instant(ns + '.optionsUnavailable'),
    retry: () => t.instant(ns + '.retry'),
    chooseFirst: (label) => t.instant(ns + '.chooseFirst', { label }),
  };
}

/** The words rou-shared-lib's upload components (rou-file-drop, rou-doc-upload, rou-multi-doc-upload) show, read from `customerApp.shared.upload.*`. */
export function uploadTexts(): RouUploadTexts {
  const t = inject(TranslateService);
  return rouUploadTextsFrom((key, params) => t.instant(key, params), 'customerApp.shared.upload');
}
