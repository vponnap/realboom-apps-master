import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import {
  RouAmountInputTexts,
  RouAppDialogTexts,
  RouCommonTableTexts,
  RouOnboardingFormTexts,
  RouPhoneNumberInputTexts,
  RouSearchableSelectTexts,
  RouTableFooterTexts,
} from 'rou-shared-lib';

/**
 * The words rou-shared-lib's components show, in the user's language. The library has no translation
 * dependency, so each `ROU_*_TEXTS` token is provided in SharedModule through these factories, backed
 * by TranslateService. Every member is a function the library calls when it needs the text, so a
 * language switch is picked up without re-providing anything.
 */
export function appDialogTexts(): RouAppDialogTexts {
  const t = inject(TranslateService);
  return {
    required: (label) => t.instant('matrimonyOps.shared.dialog.fieldRequired', { label }),
    invalidNumber: (label) => t.instant('matrimonyOps.shared.dialog.invalidNumber', { label }),
    min: (label, min) => t.instant('matrimonyOps.shared.dialog.min', { label, min }),
    max: (label, max) => t.instant('matrimonyOps.shared.dialog.max', { label, max }),
    cancel: () => t.instant('matrimonyOps.shared.dialog.cancel'),
    confirm: () => t.instant('matrimonyOps.shared.dialog.confirm'),
    working: () => t.instant('matrimonyOps.shared.dialog.working'),
  };
}

export function commonTableTexts(): RouCommonTableTexts {
  const t = inject(TranslateService);
  return {
    noRecords: () => t.instant('matrimonyOps.shared.commonTable.noRecords'),
    loadFailed: () => t.instant('matrimonyOps.shared.commonTable.loadFailed'),
    actions: () => t.instant('matrimonyOps.shared.commonTable.actions'),
    yes: () => t.instant('matrimonyOps.shared.commonTable.yes'),
    no: () => t.instant('matrimonyOps.shared.commonTable.no'),
  };
}

export function tableFooterTexts(): RouTableFooterTexts {
  const t = inject(TranslateService);
  return {
    noResults: () => t.instant('matrimonyOps.shared.tableFooter.noResults'),
    showing: () => t.instant('matrimonyOps.shared.tableFooter.showing'),
    of: () => t.instant('matrimonyOps.shared.tableFooter.of'),
    rows: () => t.instant('matrimonyOps.shared.tableFooter.rows'),
    firstPage: () => t.instant('matrimonyOps.shared.tableFooter.firstPage'),
    previousPage: () => t.instant('matrimonyOps.shared.tableFooter.previousPage'),
    nextPage: () => t.instant('matrimonyOps.shared.tableFooter.nextPage'),
  };
}

export function phoneNumberInputTexts(): RouPhoneNumberInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('matrimonyOps.shared.phoneNumberInput.label'),
    placeholder: () => t.instant('matrimonyOps.shared.phoneNumberInput.placeholder'),
    required: (label) => t.instant('matrimonyOps.shared.phoneNumberInput.required', { label }),
    invalid: () => t.instant('matrimonyOps.shared.phoneNumberInput.invalid'),
    countryLabel: () => t.instant('matrimonyOps.shared.phoneNumberInput.countryLabel'),
    searchPlaceholder: () => t.instant('matrimonyOps.shared.phoneNumberInput.searchPlaceholder'),
    noCountryFound: () => t.instant('matrimonyOps.shared.phoneNumberInput.noCountryFound'),
  };
}

export function onboardingFormTexts(): RouOnboardingFormTexts {
  const t = inject(TranslateService);
  const ns = 'matrimonyOps.shared.onboardingForm';
  return {
    required: (label) => t.instant(ns + '.required', { label }),
    invalidEmail: () => t.instant(ns + '.invalidEmail'),
    invalidPattern: (label) => t.instant(ns + '.invalidPattern', { label }),
    min: (label, min) => t.instant(ns + '.min', { label, min }),
    max: (label, max) => t.instant(ns + '.max', { label, max }),
    minLength: (label, min) => t.instant(ns + '.minLength', { label, min }),
    maxLength: (label, max) => t.instant(ns + '.maxLength', { label, max }),
    dateMin: (label, min) => t.instant(ns + '.dateMin', { label, min }),
    dateMax: (label, max) => t.instant(ns + '.dateMax', { label, max }),
    selectPlaceholder: () => t.instant(ns + '.selectPlaceholder'),
  };
}

export function searchableSelectTexts(): RouSearchableSelectTexts {
  const t = inject(TranslateService);
  const ns = 'matrimonyOps.shared.searchableSelect';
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

/** Words of the shared amount field (label, placeholder, validation), from this app's i18n bundles. */
export function amountInputTexts(): RouAmountInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('matrimonyOps.shared.amountInput.label'),
    placeholder: () => t.instant('matrimonyOps.shared.amountInput.placeholder'),
    required: (label) => t.instant('matrimonyOps.shared.amountInput.required', { label }),
    invalid: () => t.instant('matrimonyOps.shared.amountInput.invalid'),
    min: (min) => t.instant('matrimonyOps.shared.amountInput.min', { min }),
    max: (max) => t.instant('matrimonyOps.shared.amountInput.max', { max }),
    currencyLabel: () => t.instant('matrimonyOps.shared.amountInput.currencyLabel'),
  };
}
