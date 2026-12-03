import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { StatusBadge } from '../status-badge/status-badge';
import { EmptyState } from './empty-state';
import { ErrorState } from './error-state';
import { LoadingState } from './loading-state';

describe('view states', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      declarations: [EmptyState, ErrorState, LoadingState],
      imports: [CommonModule, TranslateModule.forRoot()],
    });
    const t = TestBed.inject(TranslateService);
    t.setTranslation('en', {
      walletAdminShared: {
        states: { empty: 'Nothing here', error: 'Failed', errorBody: 'Try again', loading: 'Loading...' },
        buttons: { retry: 'Retry' },
      },
    });
    t.use('en');
  });
  afterEach(() => TestBed.resetTestingModule());

  const text = (el: HTMLElement) => el.textContent?.replace(/\s+/g, ' ').trim();

  it('empty state shows the default title, or a given title and message', () => {
    const f = TestBed.createComponent(EmptyState);
    f.detectChanges();
    expect(text(f.nativeElement)).toBe('Nothing here');
    f.componentRef.setInput('title', 'No journals');
    f.componentRef.setInput('message', 'Change the filters');
    f.detectChanges();
    expect(text(f.nativeElement)).toBe('No journalsChange the filters');
  });

  it('error state shows defaults, a given message, and emits retry', () => {
    const f = TestBed.createComponent(ErrorState);
    const retries: number[] = [];
    f.componentInstance.retry.subscribe(() => retries.push(1));
    f.detectChanges();
    expect(text(f.nativeElement)).toContain('Failed');
    expect(text(f.nativeElement)).toContain('Try again');
    f.componentRef.setInput('title', 'Oops');
    f.componentRef.setInput('message', 'Server said no');
    f.detectChanges();
    expect(text(f.nativeElement)).toContain('Oops');
    expect(text(f.nativeElement)).toContain('Server said no');
    (f.nativeElement as HTMLElement).querySelector('button')?.click();
    expect(retries).toHaveLength(1);
  });

  it('loading state shows the default label or a given one', () => {
    const f = TestBed.createComponent(LoadingState);
    f.detectChanges();
    expect(text(f.nativeElement)).toBe('Loading...');
    f.componentRef.setInput('label', 'Fetching');
    f.detectChanges();
    expect(text(f.nativeElement)).toBe('Fetching');
  });

  it('status badge defaults to a neutral tone with no label or icon', () => {
    const badge = new StatusBadge();
    expect(badge.tone).toBe('neutral');
    expect(badge.label).toBe('');
    expect(badge.icon).toBe('');
  });
});
