import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { beforeEach, describe, expect, it } from 'vitest';
import en from '../../assets/i18n/en.json';
import {
  appDialogTexts,
  commonTableTexts,
  languageSwitcherTexts,
  phoneNumberInputTexts,
  tableFooterTexts,
} from './rou-shared-lib-texts';
import { screenHelpTexts } from './screen-help-texts';

describe('core i18n text providers', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      ...en,
      customerApp: {
        ...(en as { customerApp: object }).customerApp,
        screenHelp: {
          title: 'How this works',
          home: { what: 'Your start page', step1: 'Look', step3: 'Act', tip: 'Be kind' },
          bare: { what: 'Only this' },
        },
      },
    });
    translate.use('en');
  });

  const run = <T>(fn: () => T): T => TestBed.runInInjectionContext(fn);

  it('translates every app-dialog text, filling in the label and limit', () => {
    const t = run(appDialogTexts);
    expect(t.required('Age')).toContain('Age');
    expect(t.invalidNumber('Age')).toContain('Age');
    expect(t.min('Age', 18)).toContain('18');
    expect(t.max('Age', 60)).toContain('60');
    for (const text of [t.cancel(), t.confirm(), t.working()]) {
      expect(text).toBeTruthy();
      expect(text).not.toMatch(/^customerApp\./);
    }
  });

  it('translates the table, footer, phone and language texts without leaving raw keys', () => {
    const all: (string | undefined)[] = [
      ...Object.values(run(commonTableTexts)).map((f) => (f as () => string)()),
      ...Object.values(run(tableFooterTexts)).map((f) => (f as () => string)()),
      ...Object.values(run(languageSwitcherTexts)).map((f) => (f as () => string)()),
    ];
    const phone = run(phoneNumberInputTexts);
    all.push(phone.label?.(), phone.placeholder?.(), phone.invalid?.(), phone.countryLabel?.(), phone.searchPlaceholder?.(), phone.noCountryFound?.());
    all.push(phone.required?.('Mobile'));
    expect(all.length).toBeGreaterThan(15);
    expect(all.every((t) => !!t)).toBe(true);
    for (const text of all) expect(text ?? '').not.toMatch(/^customerApp\./);
    expect(phone.required?.('Mobile')).toContain('Mobile');
  });

  it('reads a screen\'s help with its steps and tip', () => {
    const help = run(screenHelpTexts);
    expect(help.title()).toBe('How this works');
    expect(help.read('home')).toEqual({ what: 'Your start page', steps: ['Look', 'Act'], tip: 'Be kind' });
  });

  it('gives an empty tip and no steps when a screen has only a summary', () => {
    expect(run(screenHelpTexts).read('bare')).toEqual({ what: 'Only this', steps: [], tip: '' });
  });

  it('shows no help panel for a screen without help text', () => {
    expect(run(screenHelpTexts).read('missing')).toBeNull();
  });
});
