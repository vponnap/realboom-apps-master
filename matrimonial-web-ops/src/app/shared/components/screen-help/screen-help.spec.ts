import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { ScreenHelp } from './screen-help';

describe('ScreenHelp', () => {
  function create(screen: string): ScreenHelp {
    const c = TestBed.runInInjectionContext(() => new ScreenHelp());
    c.screen = screen;
    c.ngOnChanges();
    return c;
  }

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    TestBed.inject(TranslateService).setTranslation('en', {
      matrimonyOps: { help: { demo: { what: 'What it is', step1: 'First', step2: 'Second', tip: 'Good to know' } } },
    });
    TestBed.inject(TranslateService).use('en');
  });

  it('reads what, the steps that exist and the tip', () => {
    const c = create('demo');

    expect(c.what).toBe('What it is');
    expect(c.steps).toEqual(['First', 'Second']);
    expect(c.tip).toBe('Good to know');
    expect(c.hasContent).toBe(true);
  });

  it('shows nothing for a screen with no help text', () => {
    expect(create('nothing').hasContent).toBe(false);
  });

  it('remembers that a person closed it', () => {
    const c = create('demo');
    c.toggle();

    expect(c.closed).toBe(true);
    expect(create('demo').closed).toBe(true);
    const again = create('demo');
    again.toggle();
    expect(create('demo').closed).toBe(false);
  });
});
