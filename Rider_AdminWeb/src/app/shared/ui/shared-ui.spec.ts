import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { SharedUiModule } from './shared-ui-module';
import { DataPager } from './data-pager/data-pager';
import { KeyValueList } from './key-value-list/key-value-list';
import { ScreenPlaceholder } from './screen-placeholder/screen-placeholder';
import { SideDrawer } from './side-drawer/side-drawer';
import { StatusBadge } from './status-badge/status-badge';
import { EmptyState } from './view-states/empty-state';
import { ErrorState } from './view-states/error-state';
import { LoadingState } from './view-states/loading-state';
import { KeyValueItem, statusTone } from './ui.constants';
import { Toast, ToastService } from '../services/toast-service';
import { SCREEN_KEY_ROUTE_DATA } from '../constants/screen-keys';

/** With no translations loaded ngx-translate returns the key itself, so templates can be asserted on keys. */

describe('shared UI components', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [SharedUiModule, TranslateModule.forRoot()] }).compileComponents();
  });

  describe('statusTone', () => {
    it('maps known codes and falls back to neutral', () => {
      expect(statusTone({ OK: 'success' }, 'OK')).toBe('success');
      expect(statusTone({ OK: 'success' }, 'WAT')).toBe('neutral');
      expect(statusTone({ OK: 'success' }, null)).toBe('neutral');
    });
  });

  describe('StatusBadge', () => {
    it('renders the label with the tone class', () => {
      const fixture = TestBed.createComponent(StatusBadge);
      fixture.componentInstance.tone = 'danger';
      fixture.componentInstance.label = 'Failed';
      fixture.detectChanges();
      const el = (fixture.nativeElement as HTMLElement).querySelector('.status-badge') as HTMLElement;
      expect(el.classList.contains('status-badge--danger')).toBe(true);
      expect(el.textContent).toContain('Failed');
    });
  });

  describe('DataPager', () => {
    function create(page: number, pageSize: number, total: number) {
      const fixture = TestBed.createComponent(DataPager);
      Object.assign(fixture.componentInstance, { page, pageSize, total });
      fixture.detectChanges();
      return fixture;
    }

    it('computes the range, pages and navigation limits (one-based)', () => {
      const cmp = create(2, 20, 45).componentInstance;
      expect([cmp.start, cmp.end, cmp.pages]).toEqual([21, 40, 3]);
      expect(cmp.hasPrevious).toBe(true);
      expect(cmp.hasNext).toBe(true);
      const last = create(3, 20, 45).componentInstance;
      expect([last.start, last.end, last.hasNext]).toEqual([41, 45, false]);
    });

    it('emits clamped page changes and size changes, and nothing when disabled or unchanged', () => {
      const cmp = create(1, 20, 45).componentInstance;
      const pages: number[] = [];
      const sizes: number[] = [];
      cmp.pageChange.subscribe((p) => pages.push(p));
      cmp.pageSizeChange.subscribe((s) => sizes.push(s));
      cmp.go(0);
      cmp.go(2);
      cmp.go(99);
      cmp.changeSize('50');
      cmp.changeSize(20);
      cmp.disabled = true;
      cmp.go(2);
      cmp.changeSize(10);
      expect(pages).toEqual([2, 3]);
      expect(sizes).toEqual([50]);
    });

    it('renders nothing when there are no rows, and the translated summary otherwise', () => {
      expect((create(1, 20, 0).nativeElement as HTMLElement).querySelector('.pager')).toBeNull();
      const text = (create(1, 20, 45).nativeElement as HTMLElement).textContent ?? '';
      expect(text).toContain('adminShared.table.showing');
    });
  });

  describe('SideDrawer', () => {
    it('renders only while open, projects content, and emits closed on Escape, backdrop and the close button', () => {
      @Component({
        standalone: true,
        imports: [SharedUiModule],
        template: `<app-side-drawer [open]="open()" title="Details" (closed)="closes.set(closes() + 1)"><p class="body">hello</p></app-side-drawer>`,
      })
      class Host {
        open = signal(false);
        closes = signal(0);
      }
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({ imports: [Host, TranslateModule.forRoot()] });
        const fixture = TestBed.createComponent(Host);
      const el = fixture.nativeElement as HTMLElement;
      fixture.detectChanges();
      expect(el.querySelector('.drawer')).toBeNull();

      fixture.componentInstance.open.set(true);
      fixture.detectChanges();
      expect(el.querySelector('.drawer__title')?.textContent).toContain('Details');
      expect(el.querySelector('.body')?.textContent).toBe('hello');

      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      (el.querySelector('.drawer__backdrop') as HTMLElement).click();
      (el.querySelector('.drawer__close') as HTMLElement).click();
      expect(fixture.componentInstance.closes()).toBe(3);
    });

    it('ignores Escape while closed', () => {
      const cmp = TestBed.createComponent(SideDrawer).componentInstance;
      const spy = vi.fn();
      cmp.closed.subscribe(spy);
      cmp.onEscape();
      expect(spy).not.toHaveBeenCalled();
    });
  });

  describe('KeyValueList', () => {
    it('renders labels (key or literal), values, the placeholder for empty values and badges', () => {
      const fixture = TestBed.createComponent(KeyValueList);
      const items: KeyValueItem[] = [
        { labelKey: 'adminTrain.common.pnr', value: '1234567890', mono: true, copyable: true },
        { label: 'Literal', value: null },
        { label: 'State', value: 'Paid', tone: 'success' },
      ];
      fixture.componentInstance.items = items;
      fixture.detectChanges();
      const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
      expect(text).toContain('adminTrain.common.pnr');
      expect(text).toContain('1234567890');
      expect(text).toContain('Literal');
      expect(text).toContain('adminShared.fields.none');
      expect((fixture.nativeElement as HTMLElement).querySelector('.status-badge--success')).not.toBeNull();
    });

    it('copy raises a translated success toast, or an error toast when the clipboard refuses', async () => {
      const fixture = TestBed.createComponent(KeyValueList);
      let toasts: Toast[] = [];
      TestBed.inject(ToastService).toasts$.subscribe((t) => (toasts = t));
      const item: KeyValueItem = { label: 'PNR', value: '99', copyable: true };

      Object.assign(navigator, { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
      await fixture.componentInstance.copy(item);
      expect(toasts.at(-1)).toMatchObject({ type: 'success', message: 'adminShared.toast.copied' });

      Object.assign(navigator, { clipboard: { writeText: vi.fn().mockRejectedValue(new Error('denied')) } });
      document.execCommand = vi.fn().mockReturnValue(false);
      await fixture.componentInstance.copy(item);
      expect(toasts.at(-1)).toMatchObject({ type: 'error', message: 'adminShared.toast.copyFailed' });
    });
  });

  describe('view states', () => {
    it('LoadingState shows the default or given label', () => {
      const fixture = TestBed.createComponent(LoadingState);
      fixture.detectChanges();
      expect((fixture.nativeElement as HTMLElement).textContent).toContain('adminShared.states.loading');
      fixture.componentRef.setInput('label', 'Syncing');
      fixture.detectChanges();
      expect((fixture.nativeElement as HTMLElement).textContent).toContain('Syncing');
    });

    it('EmptyState shows the default title and an optional message', () => {
      const fixture = TestBed.createComponent(EmptyState);
      fixture.componentInstance.message = 'No bookings match your filters.';
      fixture.detectChanges();
      const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
      expect(text).toContain('adminShared.states.empty');
      expect(text).toContain('No bookings match your filters.');
    });

    it('ErrorState shows the message and emits retry', () => {
      const fixture = TestBed.createComponent(ErrorState);
      fixture.componentInstance.message = 'Could not load data';
      const spy = vi.fn();
      fixture.componentInstance.retry.subscribe(spy);
      fixture.detectChanges();
      const el = fixture.nativeElement as HTMLElement;
      expect(el.textContent).toContain('Could not load data');
      (el.querySelector('button') as HTMLButtonElement).click();
      expect(spy).toHaveBeenCalledTimes(1);
    });
  });

  describe('ScreenPlaceholder', () => {
    it('shows the route screen key and the translated placeholder text', () => {
      TestBed.overrideProvider(ActivatedRoute, { useValue: { snapshot: { data: { [SCREEN_KEY_ROUTE_DATA]: 'admin.train-admin.pnr' } } } });
      const fixture = TestBed.createComponent(ScreenPlaceholder);
      fixture.detectChanges();
      const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
      expect(text).toContain('admin.train-admin.pnr');
      expect(text).toContain('adminShared.placeholder.title');
    });
  });
});
