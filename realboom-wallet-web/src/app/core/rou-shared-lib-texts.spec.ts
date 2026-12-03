import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import en from '../../assets/i18n/en.json';
import {
  appDialogTexts, commonTableTexts, languageSwitcherTexts, phoneNumberInputTexts, tableFooterTexts,
} from './rou-shared-lib-texts';

function lookup(tree: unknown, key: string): unknown {
  return key.split('.').reduce<unknown>((node, part) => (node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined), tree);
}

describe('rou-shared-lib texts', () => {
  const asked: { key: string; params?: unknown }[] = [];

  beforeEach(() => {
    asked.length = 0;
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: { instant: (key: string, params?: unknown) => (asked.push({ key, params }), `T:${key}`) } }],
    });
  });
  afterEach(() => TestBed.resetTestingModule());

  const factories = { appDialogTexts, commonTableTexts, tableFooterTexts, phoneNumberInputTexts, languageSwitcherTexts };

  it.each(Object.entries(factories))('%s translates every member through a key that exists in en.json', (_name, factory) => {
    const texts = TestBed.runInInjectionContext(() => factory()) as unknown as Record<string, (...args: unknown[]) => string>;
    const members = Object.values(texts);
    expect(members.length).toBeGreaterThan(1);
    for (const member of members) expect(member('Field', 5)).toMatch(/^T:/);
    expect(asked.length).toBe(members.length);
    for (const { key } of asked) expect(typeof lookup(en, key), key).toBe('string');
  });

  it('passes the field label and the limit as translation params', () => {
    const dialog = TestBed.runInInjectionContext(() => appDialogTexts());
    dialog.required('Amount');
    dialog.min('Amount', 1);
    dialog.max('Amount', 9);
    expect(asked.map((a) => a.params)).toEqual([{ label: 'Amount' }, { label: 'Amount', min: 1 }, { label: 'Amount', max: 9 }]);
  });
});
