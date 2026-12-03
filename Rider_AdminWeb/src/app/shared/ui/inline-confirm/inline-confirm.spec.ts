import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { vi } from 'vitest';
import { SharedUiModule } from '../shared-ui-module';
import { InlineConfirm } from './inline-confirm';

describe('InlineConfirm', () => {
  beforeEach(async () => {
    vi.useFakeTimers();
    await TestBed.configureTestingModule({ imports: [SharedUiModule, TranslateModule.forRoot()] }).compileComponents();
  });
  afterEach(() => vi.useRealTimers());

  function create(setup: (c: InlineConfirm) => void = () => undefined) {
    const fixture = TestBed.createComponent(InlineConfirm);
    setup(fixture.componentInstance);
    fixture.detectChanges();
    return fixture;
  }

  function buttons(root: HTMLElement): HTMLButtonElement[] {
    return Array.from(root.querySelectorAll('button'));
  }

  it('shows the title, message and custom labels, and gives each instance its own id', () => {
    const a = create((c) => Object.assign(c, { title: 'Sure?', message: 'This cannot be undone', confirmLabel: 'Do it', cancelLabel: 'Back' }));
    const text = (a.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Sure?');
    expect(text).toContain('This cannot be undone');
    expect(buttons(a.nativeElement).map((b) => b.textContent?.trim())).toEqual(['Do it', 'Back']);
    expect(create().componentInstance.uid).not.toBe(a.componentInstance.uid);
  });

  it('falls back to the translated default labels and the danger styling', () => {
    const f = create((c) => (c.variant = 'danger'));
    const el = f.nativeElement as HTMLElement;
    expect(buttons(el).map((b) => b.textContent?.trim())).toEqual(['adminShared.buttons.confirm', 'adminShared.buttons.cancel']);
    expect(el.querySelector('.wk-note--danger')).not.toBeNull();
    expect(el.querySelector('.btn-danger')).not.toBeNull();
  });

  it('confirms without a reason and emits an empty string', () => {
    const f = create();
    const emitted: string[] = [];
    f.componentInstance.confirmed.subscribe((v) => emitted.push(v));
    buttons(f.nativeElement)[0].click();
    expect(emitted).toEqual(['']);
  });

  it('cancels from the button and from Escape', () => {
    const f = create();
    let cancelled = 0;
    f.componentInstance.cancelled.subscribe(() => cancelled++);
    buttons(f.nativeElement)[1].click();
    (f.nativeElement as HTMLElement).querySelector('.ic')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(cancelled).toBe(2);
  });

  it('requires a reason when asked: shows the error and does not emit until one is typed', () => {
    const f = create((c) => Object.assign(c, { withReason: true, reasonLabel: 'Reason', maxLength: 5 }));
    const el = f.nativeElement as HTMLElement;
    const emitted: string[] = [];
    f.componentInstance.confirmed.subscribe((v) => emitted.push(v));
    expect(f.componentInstance.reasonInvalid).toBe(true);

    buttons(el)[0].click();
    f.changeDetectorRef.markForCheck();
    f.detectChanges();
    expect(emitted).toEqual([]);
    expect(f.componentInstance.touched).toBe(true);
    expect(el.textContent).toContain('adminShared.validation.required');

    f.componentInstance.reason = '  abcdefgh  ';
    buttons(el)[0].click();
    expect(emitted).toEqual(['abcde']);
  });

  it('accepts an empty reason when it is optional', () => {
    const f = create((c) => Object.assign(c, { withReason: true, reasonRequired: false }));
    const emitted: string[] = [];
    f.componentInstance.confirmed.subscribe((v) => emitted.push(v));
    f.componentInstance.submit();
    expect(f.componentInstance.reasonInvalid).toBe(false);
    expect(emitted).toEqual(['']);
  });

  it('does nothing while busy or disabled by the parent', () => {
    const f = create();
    const c = f.componentInstance;
    const confirmed = vi.fn();
    const cancelled = vi.fn();
    c.confirmed.subscribe(confirmed);
    c.cancelled.subscribe(cancelled);
    c.busy = true;
    c.submit();
    c.cancel();
    c.busy = false;
    c.confirmDisabled = true;
    c.submit();
    expect(confirmed).not.toHaveBeenCalled();
    expect(cancelled).not.toHaveBeenCalled();
  });

  it('moves focus to its first control after rendering', () => {
    const f = create();
    const focus = vi.spyOn(HTMLElement.prototype, 'focus');
    try {
      vi.runAllTimers();
      expect(focus).toHaveBeenCalled();
    } finally {
      focus.mockRestore();
    }
  });
});
