import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import {
  appDialogTexts,
  commonTableTexts,
  onboardingFormTexts,
  phoneNumberInputTexts,
  searchableSelectTexts,
  tableFooterTexts,
} from './rou-shared-lib-texts';

describe('rou-shared-lib text factories', () => {
  const instant = vi.fn((key: string, params?: unknown) => (params ? `${key}|${JSON.stringify(params)}` : key));

  beforeEach(() => {
    instant.mockClear();
    TestBed.configureTestingModule({ providers: [{ provide: TranslateService, useValue: { instant } }] });
  });

  function run<T>(factory: () => T): T {
    return TestBed.runInInjectionContext(factory);
  }

  it('appDialogTexts translates labels with their parameters', () => {
    const t = run(appDialogTexts);
    expect(t.required('Name')).toBe('matrimonyOps.shared.dialog.fieldRequired|{"label":"Name"}');
    expect(t.invalidNumber('Age')).toBe('matrimonyOps.shared.dialog.invalidNumber|{"label":"Age"}');
    expect(t.min('Age', 18)).toBe('matrimonyOps.shared.dialog.min|{"label":"Age","min":18}');
    expect(t.max('Age', 60)).toBe('matrimonyOps.shared.dialog.max|{"label":"Age","max":60}');
    expect(t.cancel()).toBe('matrimonyOps.shared.dialog.cancel');
    expect(t.confirm()).toBe('matrimonyOps.shared.dialog.confirm');
    expect(t.working()).toBe('matrimonyOps.shared.dialog.working');
  });

  it('commonTableTexts reads the commonTable namespace', () => {
    const t = run(commonTableTexts);
    expect([t.noRecords(), t.loadFailed(), t.actions(), t.yes(), t.no()]).toEqual([
      'matrimonyOps.shared.commonTable.noRecords',
      'matrimonyOps.shared.commonTable.loadFailed',
      'matrimonyOps.shared.commonTable.actions',
      'matrimonyOps.shared.commonTable.yes',
      'matrimonyOps.shared.commonTable.no',
    ]);
  });

  it('tableFooterTexts reads the tableFooter namespace', () => {
    const t = run(tableFooterTexts);
    expect([t.noResults(), t.showing(), t.of(), t.rows(), t.firstPage(), t.previousPage(), t.nextPage()]).toEqual(
      ['noResults', 'showing', 'of', 'rows', 'firstPage', 'previousPage', 'nextPage'].map(
        (k) => `matrimonyOps.shared.tableFooter.${k}`,
      ),
    );
  });

  it('phoneNumberInputTexts reads the phone namespace and passes the label', () => {
    const t = run(phoneNumberInputTexts);
    expect([t.label(), t.placeholder(), t.invalid(), t.countryLabel?.(), t.searchPlaceholder?.(), t.noCountryFound?.()]).toEqual(
      ['label', 'placeholder', 'invalid', 'countryLabel', 'searchPlaceholder', 'noCountryFound'].map(
        (k) => `matrimonyOps.shared.phoneNumberInput.${k}`,
      ),
    );
    expect(t.required('Phone')).toBe('matrimonyOps.shared.phoneNumberInput.required|{"label":"Phone"}');
  });

  it('onboardingFormTexts reads the onboardingForm namespace with parameters', () => {
    const t = run(onboardingFormTexts);
    const ns = 'matrimonyOps.shared.onboardingForm';
    expect(t.required('A')).toBe(`${ns}.required|{"label":"A"}`);
    expect(t.invalidEmail()).toBe(`${ns}.invalidEmail`);
    expect(t.invalidPattern('A')).toBe(`${ns}.invalidPattern|{"label":"A"}`);
    expect(t.min('A', 1)).toBe(`${ns}.min|{"label":"A","min":1}`);
    expect(t.max('A', 2)).toBe(`${ns}.max|{"label":"A","max":2}`);
    expect(t.minLength('A', 3)).toBe(`${ns}.minLength|{"label":"A","min":3}`);
    expect(t.maxLength('A', 4)).toBe(`${ns}.maxLength|{"label":"A","max":4}`);
    expect(t.dateMin('A', 'x')).toBe(`${ns}.dateMin|{"label":"A","min":"x"}`);
    expect(t.dateMax('A', 'y')).toBe(`${ns}.dateMax|{"label":"A","max":"y"}`);
    expect(t.selectPlaceholder()).toBe(`${ns}.selectPlaceholder`);
  });

  it('searchableSelectTexts reads the searchableSelect namespace and passes the label to chooseFirst', () => {
    const t = run(searchableSelectTexts);
    const ns = 'matrimonyOps.shared.searchableSelect';
    expect(t.placeholder()).toBe(`${ns}.placeholder`);
    expect(t.other()).toBe(`${ns}.other`);
    expect(t.otherPlaceholder()).toBe(`${ns}.otherPlaceholder`);
    expect(t.backToList()).toBe(`${ns}.backToList`);
    expect(t.clear()).toBe(`${ns}.clear`);
    expect(t.noMatch('Tulu')).toBe(`${ns}.noMatch|{"typed":"Tulu"}`);
    expect(t.loading()).toBe(`${ns}.loading`);
    expect(t.optionsUnavailable()).toBe(`${ns}.optionsUnavailable`);
    expect(t.retry()).toBe(`${ns}.retry`);
    expect(t.chooseFirst('Country')).toBe(`${ns}.chooseFirst|{"label":"Country"}`);
  });
});
