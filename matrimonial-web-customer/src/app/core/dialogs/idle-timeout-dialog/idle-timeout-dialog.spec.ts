import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import en from '../../../../assets/i18n/en.json';
import { IdleTimeoutDialog, IdleTimeoutDialogData } from './idle-timeout-dialog';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

describe('IdleTimeoutDialog', () => {
  const close = vi.fn();

  function render(data: IdleTimeoutDialogData) {
    close.mockClear();
    TestBed.configureTestingModule({
      declarations: [IdleTimeoutDialog],
      imports: [CommonModule, TranslateModule.forRoot()],
      providers: [
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: data },
      ],
    });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', en);
    translate.use('en');
    const fixture = TestBed.createComponent(IdleTimeoutDialog);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => TestBed.resetTestingModule());

  it('shows the countdown and both choices in warning mode', () => {
    const fixture = render({ mode: 'warning', secondsLeft$: of(17) });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent).toContain('Are you still there?');
    expect(el.querySelector('p')?.textContent).toContain('17 seconds');
    const buttons = Array.from(el.querySelectorAll('button'));
    expect(buttons.map((b) => b.textContent?.trim())).toEqual(['Log out', 'Stay signed in']);
    expect(fixture.componentInstance.isWarning).toBe(true);
  });

  it('closes with stay or logout from the warning buttons', () => {
    const fixture = render({ mode: 'warning', secondsLeft$: of(5) });
    const [logout, stay] = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'));
    stay.click();
    expect(close).toHaveBeenLastCalledWith('stay');
    logout.click();
    expect(close).toHaveBeenLastCalledWith('logout');
  });

  it('shows a single dismiss button once the session has expired', () => {
    const fixture = render({ mode: 'expired' });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h2')?.textContent).toContain('Session timed out');
    const buttons = el.querySelectorAll('button');
    expect(buttons).toHaveLength(1);
    expect(buttons[0].textContent).toContain('Log in again');
    buttons[0].click();
    expect(close).toHaveBeenCalledWith();
  });
});
