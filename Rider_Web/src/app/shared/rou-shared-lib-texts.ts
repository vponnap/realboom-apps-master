import { inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import {
  RouAddressInputTexts,
  RouAmountInputTexts,
  RouCommonTableTexts,
  RouImageCropDialogTexts,
  RouLanguageSwitcherTexts,
  RouLegalProfileTexts,
  RouLookupTexts,
  RouPhoneNumberInputTexts,
  RouTableFooterTexts,
  RouUploadTexts,
  rouUploadTextsFrom,
} from 'rou-shared-lib';

/**
 * The words rou-shared-lib's UI components show, in the user's language. The library has no
 * translation dependency, so each `ROU_*_TEXTS` token is provided here through a factory backed by
 * TranslateService (every member is called when needed, so a language switch is picked up).
 * The confirm/prompt dialog's words live in app-dialog-texts.ts.
 */
export function commonTableTexts(): RouCommonTableTexts {
  const t = inject(TranslateService);
  return {
    noRecords: () => t.instant('shared.commonTable.noRecords'),
    loadFailed: () => t.instant('shared.commonTable.loadFailed'),
    actions: () => t.instant('shared.commonTable.actions'),
    yes: () => t.instant('shared.commonTable.yes'),
    no: () => t.instant('shared.commonTable.no'),
  };
}

export function lookupTexts(): RouLookupTexts {
  const t = inject(TranslateService);
  return {
    search: () => t.instant('shared.lookup.search'),
    typeToSearch: (min) => t.instant('shared.lookup.typeToSearch', { min }),
    noResults: () => t.instant('shared.lookup.noResults'),
    loadFailed: () => t.instant('shared.lookup.loadFailed'),
    retry: () => t.instant('shared.lookup.retry'),
    selected: (count) => t.instant('shared.lookup.selected', { count }),
    clearSelection: () => t.instant('shared.lookup.clearSelection'),
    cancel: () => t.instant('shared.lookup.cancel'),
    select: () => t.instant('shared.lookup.select'),
  };
}

export function tableFooterTexts(): RouTableFooterTexts {
  const t = inject(TranslateService);
  return {
    noResults: () => t.instant('shared.tableFooter.noResults'),
    showing: () => t.instant('shared.tableFooter.showing'),
    of: () => t.instant('shared.tableFooter.of'),
    rows: () => t.instant('shared.tableFooter.rows'),
    firstPage: () => t.instant('shared.tableFooter.firstPage'),
    previousPage: () => t.instant('shared.tableFooter.previousPage'),
    nextPage: () => t.instant('shared.tableFooter.nextPage'),
  };
}

export function addressInputTexts(): RouAddressInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('shared.addressInput.label'),
    linesLabel: () => t.instant('shared.addressInput.lines.label'),
    linesPlaceholder: () => t.instant('shared.addressInput.lines.placeholder'),
    landmarkLabel: () => t.instant('shared.addressInput.landmark.label'),
    landmarkPlaceholder: () => t.instant('shared.addressInput.landmark.placeholder'),
    cityLabel: () => t.instant('shared.addressInput.city.label'),
    cityPlaceholder: () => t.instant('shared.addressInput.city.placeholder'),
    stateLabel: () => t.instant('shared.addressInput.state.label'),
    statePlaceholder: () => t.instant('shared.addressInput.state.placeholder'),
    pincodeLabel: () => t.instant('shared.addressInput.pincode.label'),
    pincodePlaceholder: () => t.instant('shared.addressInput.pincode.placeholder'),
    countryLabel: () => t.instant('shared.addressInput.country.label'),
    linesRequired: () => t.instant('shared.addressInput.errors.linesRequired'),
    cityRequired: () => t.instant('shared.addressInput.errors.cityRequired'),
    stateRequired: () => t.instant('shared.addressInput.errors.stateRequired'),
    pincodeRequired: () => t.instant('shared.addressInput.errors.pincodeRequired'),
    pincodeInvalid: () => t.instant('shared.addressInput.errors.pincodeInvalid'),
  };
}

export function phoneNumberInputTexts(): RouPhoneNumberInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('shared.phoneNumberInput.label'),
    placeholder: () => t.instant('shared.phoneNumberInput.placeholder'),
    required: (label) => t.instant('shared.phoneNumberInput.required', { label }),
    invalid: () => t.instant('shared.phoneNumberInput.invalid'),
    countryLabel: () => t.instant('shared.phoneNumberInput.country'),
    searchPlaceholder: () => t.instant('shared.phoneNumberInput.searchPlaceholder'),
    noCountryFound: () => t.instant('shared.phoneNumberInput.noCountryFound'),
  };
}

export function languageSwitcherTexts(): RouLanguageSwitcherTexts {
  const t = inject(TranslateService);
  return {
    change: () => t.instant('header.language.change'),
    label: () => t.instant('header.language.label'),
  };
}

export function imageCropDialogTexts(): RouImageCropDialogTexts {
  const t = inject(TranslateService);
  return {
    eyebrow: () => t.instant('shared.imageCropDialog.eyebrow'),
    title: () => t.instant('shared.imageCropDialog.title'),
    subtitle: () => t.instant('shared.imageCropDialog.subtitle'),
    close: () => t.instant('shared.imageCropDialog.close'),
    preview: () => t.instant('shared.imageCropDialog.preview'),
    previewAlt: () => t.instant('shared.imageCropDialog.previewAlt'),
    previewNote: () => t.instant('shared.imageCropDialog.previewNote'),
    tipDrag: () => t.instant('shared.imageCropDialog.tips.drag'),
    tipCenter: () => t.instant('shared.imageCropDialog.tips.center'),
    cancel: () => t.instant('shared.imageCropDialog.cancel'),
    useImage: () => t.instant('shared.imageCropDialog.useImage'),
  };
}

/** Words of the shared amount field (label, placeholder, validation), from this app's i18n bundles. */
export function amountInputTexts(): RouAmountInputTexts {
  const t = inject(TranslateService);
  return {
    label: () => t.instant('shared.amountInput.label'),
    placeholder: () => t.instant('shared.amountInput.placeholder'),
    required: (label) => t.instant('shared.amountInput.required', { label }),
    invalid: () => t.instant('shared.amountInput.invalid'),
    min: (min) => t.instant('shared.amountInput.min', { min }),
    max: (max) => t.instant('shared.amountInput.max', { max }),
    currencyLabel: () => t.instant('shared.amountInput.currencyLabel'),
  };
}

/** Words of the shared legal-profile form (entity, tax ids, addresses), from this app's i18n bundles. */
export function legalProfileTexts(): RouLegalProfileTexts {
  const t = inject(TranslateService);
  const k = (key: string) => () => t.instant('legalProfile.' + key);
  const label = (group: string) => (code: string) => {
    const key = 'legalProfile.' + group + '.' + code;
    const text = t.instant(key);
    return text === key ? code : text;
  };
  return {
    entitySection: k('entitySection'),
    entityTypeLabel: k('entityTypeLabel'),
    entityTypeNone: k('entityTypeNone'),
    entityType: label('entityTypes'),
    legalNameLabel: k('legalNameLabel'),
    tradingNameLabel: k('tradingNameLabel'),
    registrationNumberLabel: k('registrationNumberLabel'),
    registrationCountryLabel: k('registrationCountryLabel'),
    countryNone: k('countryNone'),
    taxSection: k('taxSection'),
    taxRegisteredLabel: k('taxRegisteredLabel'),
    taxTypeLabel: k('taxTypeLabel'),
    taxType: label('taxTypes'),
    taxValueLabel: k('taxValueLabel'),
    taxExample: (example) => t.instant('legalProfile.taxExample', { example }),
    addTaxId: k('addTaxId'),
    removeTaxId: k('removeTaxId'),
    noTaxIds: k('noTaxIds'),
    addressSection: k('addressSection'),
    registeredAddress: k('registeredAddress'),
    operatingAddress: k('operatingAddress'),
    operatingDifferent: k('operatingDifferent'),
    line1Label: k('line1Label'),
    line2Label: k('line2Label'),
    cityLabel: k('cityLabel'),
    regionLabel: k('regionLabel'),
    postalCodeLabel: k('postalCodeLabel'),
    addressCountryLabel: k('addressCountryLabel'),
    noPostalCodes: k('noPostalCodes'),
    error: (key) => label('errors')(key.replace(/^legalProfile\./, '')),
  };
}

/** The words rou-shared-lib's upload components (rou-file-drop, rou-doc-upload, rou-multi-doc-upload) show, read from `shared.upload.*`. */
export function uploadTexts(): RouUploadTexts {
  const t = inject(TranslateService);
  return rouUploadTextsFrom((key, params) => t.instant(key, params), 'shared.upload');
}
