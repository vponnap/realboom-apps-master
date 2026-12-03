import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import {
  RouAppDialogTexts,
  RouCommonTableTexts,
  RouLanguageSwitcherTexts,
  RouPhoneNumberInputTexts,
  RouTableFooterTexts,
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
    required: (label) => t.instant('walletApp.shared.appDialog.fieldRequired', { label }),
    invalidNumber: (label) => t.instant('walletApp.shared.appDialog.invalidNumber', { label }),
    min: (label, min) => t.instant('walletApp.shared.appDialog.min', { label, min }),
    max: (label, max) => t.instant('walletApp.shared.appDialog.max', { label, max }),
    cancel: () => t.instant('walletApp.shared.appDialog.defaultCancel'),
    confirm: () => t.instant('walletApp.shared.appDialog.defaultConfirm'),
    working: () => t.instant('walletApp.shared.appDialog.defaultLoading'),
  };
}

export function commonTableTexts(): RouCommonTableTexts {
  const t = inject(TranslateService);
  return {
    noRecords: () => t.instant('walletApp.shared.commonTable.noRecords'),
    loadFailed: () => t.instant('walletApp.shared.commonTable.loadFailed'),
    actions: () => t.instant('walletApp.shared.commonTable.actions'),
    yes: () => t.instant('walletApp.shared.commonTable.yes'),
    no: () => t.instant('walletApp.shared.commonTable.no'),
  };
}

export function tableFooterTexts(): RouTableFooterTexts {
  const t = inject(TranslateService);
  return {
    noResults: () => t.instant('walletApp.shared.tableFooter.noResults'),
    showing: () => t.instant('walletApp.shared.tableFooter.showing'),
    of: () => t.instant('walletApp.shared.tableFooter.of'),
    rows: () => t.instant('walletApp.shared.tableFooter.rows'),
    firstPage: () => t.instant('walletApp.shared.tableFooter.firstPage'),
    previousPage: () => t.instant('walletApp.shared.tableFooter.previousPage'),
    nextPage: () => t.instant('walletApp.shared.tableFooter.nextPage'),
  };
}

export function phoneNumberInputTexts(): RouPhoneNumberInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('walletApp.shared.phoneNumberInput.label'),
    placeholder: () => t.instant('walletApp.shared.phoneNumberInput.placeholder'),
    required: (label) => t.instant('walletApp.shared.phoneNumberInput.required', { label }),
    invalid: () => t.instant('walletApp.shared.phoneNumberInput.invalid'),
  };
}

export function languageSwitcherTexts(): RouLanguageSwitcherTexts {
  const t = inject(TranslateService);
  return {
    change: () => t.instant('walletApp.language.change'),
    label: () => t.instant('walletApp.language.label'),
  };
}
