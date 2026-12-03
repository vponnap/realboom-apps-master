import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { appDialogTexts } from './app-dialog-texts';
import { screenHelpTexts } from './screen-help-texts';
import { commonTableTexts, phoneNumberInputTexts, tableFooterTexts } from './table-texts';

describe('translated text providers', () => {
  let translate: TranslateService;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    translate = TestBed.inject(TranslateService);
  });

  it('dialog texts read their keys and pass the field and bounds', () => {
    translate.setTranslation('en', {
      adminShared: {
        validation: { required: 'R {{field}}', invalidNumber: 'N {{field}}', min: 'min {{field}} {{min}}', max: 'max {{field}} {{max}}' },
        buttons: { cancel: 'Cancel', ok: 'OK' },
        dialog: { working: 'Working' },
      },
    });
    translate.use('en');
    const t = TestBed.runInInjectionContext(() => appDialogTexts());
    expect(t.required('Name')).toBe('R Name');
    expect(t.invalidNumber('Qty')).toBe('N Qty');
    expect(t.min('Qty', 3)).toBe('min Qty 3');
    expect(t.max('Qty', 9)).toBe('max Qty 9');
    expect(t.cancel()).toBe('Cancel');
    expect(t.confirm()).toBe('OK');
    expect(t.working()).toBe('Working');
  });

  it('table texts read the table and footer keys', () => {
    translate.setTranslation('en', {
      adminShared: {
        commonTable: { noRecords: 'none', loadFailed: 'failed', actions: 'Actions', yes: 'Y', no: 'N' },
        tableFooter: { noResults: 'nr', showing: 'sh', of: 'of', rows: 'rows', firstPage: 'first', previousPage: 'prev', nextPage: 'next' },
      },
    });
    translate.use('en');
    const table = TestBed.runInInjectionContext(() => commonTableTexts());
    expect([table.noRecords(), table.loadFailed(), table.actions(), table.yes(), table.no()]).toEqual(['none', 'failed', 'Actions', 'Y', 'N']);
    const footer = TestBed.runInInjectionContext(() => tableFooterTexts());
    expect([footer.noResults(), footer.showing(), footer.of(), footer.rows(), footer.firstPage(), footer.previousPage(), footer.nextPage()])
      .toEqual(['nr', 'sh', 'of', 'rows', 'first', 'prev', 'next']);
  });

  it('phone number input texts read their keys and pass the label', () => {
    translate.setTranslation('en', {
      adminShared: {
        phoneNumberInput: { label: 'Phone', placeholder: 'ph', required: '{{label}} is required', invalid: 'bad', countryLabel: 'Country', searchPlaceholder: 'Search', noCountryFound: 'None' },
      },
    });
    translate.use('en');
    const t = TestBed.runInInjectionContext(() => phoneNumberInputTexts());
    expect([t.label!(), t.placeholder!(), t.invalid!(), t.countryLabel!(), t.searchPlaceholder!(), t.noCountryFound!()]).toEqual(['Phone', 'ph', 'bad', 'Country', 'Search', 'None']);
    expect(t.required!('Mobile')).toBe('Mobile is required');
  });

  it('screen help returns the what, the present steps in order and the tip', () => {
    translate.setTranslation('en', {
      adminHelp: { title: 'Help', demo: { what: 'W', step1: 'S1', step3: 'S3', tip: 'T' }, bare: { what: 'only' } },
    });
    translate.use('en');
    const help = TestBed.runInInjectionContext(() => screenHelpTexts());
    expect(help.title()).toBe('Help');
    expect(help.read('demo')).toEqual({ what: 'W', steps: ['S1', 'S3'], tip: 'T' });
    expect(help.read('bare')).toEqual({ what: 'only', steps: [], tip: '' });
  });

  it('screen help has nothing for a screen without a "what" text', () => {
    const help = TestBed.runInInjectionContext(() => screenHelpTexts());
    expect(help.read('missing')).toBeNull();
  });
});
