import { vi } from 'vitest';
import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ScreenHelp } from './screen-help';

describe('ScreenHelp rendering', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ declarations: [ScreenHelp], imports: [CommonModule, TranslateModule.forRoot()] });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      walletHelp: { title: 'Help', demo: { what: 'What it is', step1: 'First', step2: 'Second', tip: 'Good to know' }, bare: { what: 'Only this' } },
    });
    translate.use('en');
  });
  afterEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  function render(screen: string) {
    const fixture = TestBed.createComponent(ScreenHelp);
    fixture.componentRef.setInput('screen', screen);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the explanation, the numbered steps and the tip', () => {
    const el: HTMLElement = render('demo').nativeElement;
    expect(el.querySelector('.sh__what')?.textContent).toContain('What it is');
    expect([...el.querySelectorAll('.sh__steps li')].map((li) => li.textContent)).toEqual(['First', 'Second']);
    expect(el.querySelector('.sh__tip')?.textContent).toContain('Good to know');
    expect(el.querySelector('.sh__toggle')?.getAttribute('aria-expanded')).toBe('true');
  });

  it('omits the steps and tip when the screen has none', () => {
    const el: HTMLElement = render('bare').nativeElement;
    expect(el.querySelector('.sh__steps')).toBeNull();
    expect(el.querySelector('.sh__tip')).toBeNull();
  });

  it('renders nothing for a screen without help', () => {
    expect((render('unknown').nativeElement as HTMLElement).querySelector('.sh')).toBeNull();
  });

  it('collapses on click and stays collapsed when shown again', () => {
    const fixture = render('demo');
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.sh__toggle')?.click();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('.sh__body')).toBeNull();
    expect((fixture.nativeElement as HTMLElement).querySelector('.sh--closed')).not.toBeNull();
    const again = render('demo');
    expect((again.nativeElement as HTMLElement).querySelector('.sh__body')).toBeNull();
  });

  it('keeps working when storage is unavailable', () => {
    const fixture = render('demo');
    const spy = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    fixture.componentInstance.toggle();
    expect(fixture.componentInstance.closed).toBe(true);
    spy.mockRestore();
  });
});
