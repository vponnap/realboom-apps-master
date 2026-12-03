import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { TrainAdminBookings } from './bookings';
import { EMPTY_STATUS_COUNTS, SEARCH_DEBOUNCE_MS } from './bookings.constants';
import { BookingListView, TrainBooking } from './bookings.models';
import { TrainBookingsService } from './bookings.service';

const row = (id: string, over: Partial<TrainBooking> = {}): TrainBooking =>
  partial<TrainBooking>({
    id, pnr: 'P1', userName: 'Asha', userPhone: '999', trainNumber: '12345', trainName: 'Express', journeyDate: '2026-11-01',
    from: 'PUNE', to: 'BCT', travelClass: 'SL', distance: 120, amount: { code: 'INR', value: 500 }, paymentStatus: 'Paid', bookingStatus: 'Confirmed', ...over,
  });

const view = (items: TrainBooking[], total = items.length): BookingListView => ({
  items, total, page: 1, pageSize: 10, totalPages: 1, statusCounts: { ...EMPTY_STATUS_COUNTS, All: total, Confirmed: 2 },
});

describe('TrainAdminBookings logic', () => {
  const service = { list: vi.fn(), exportCsv: vi.fn() };
  const errors = { messageFor: vi.fn(), notify: vi.fn() };
  const notifier = { success: vi.fn() };
  const tz = { formatDateTime: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    service.list.mockReset().mockReturnValue(of(view([row('a'), row('b')], 25)));
    service.exportCsv.mockReset();
    errors.messageFor.mockReset().mockReturnValue('load failed');
    errors.notify.mockReset();
    notifier.success.mockReset();
    tz.formatDateTime.mockReset().mockImplementation((v: string) => `d:${v}`);
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainBookingsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouTimezoneService, useValue: tz },
        { provide: LOCALE_ID, useValue: 'en-IN' },
      ],
    });
  });
  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminBookings {
    const c = TestBed.runInInjectionContext(() => new TrainAdminBookings());
    c.ngOnInit();
    return c;
  }

  it('loads rows, totals, counts and stat cards', () => {
    const c = create();
    expect(c.rows).toHaveLength(2);
    expect(c.total).toBe(25);
    expect(c.counts.Confirmed).toBe(2);
    expect(c.statCards.length).toBeGreaterThan(0);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).toBeInstanceOf(Date);
    c.ngOnDestroy();
  });

  it('shows the load error and clears rows', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.loadError).toBe('load failed');
    expect(c.rows).toEqual([]);
    expect(c.total).toBe(0);
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('ignores stale responses and stale errors', () => {
    const first = new Subject<BookingListView>();
    service.list.mockReturnValueOnce(first);
    const c = create();
    service.list.mockReturnValue(of(view([row('fresh')])));
    c.load();
    first.next(view([row('stale')]));
    expect(c.rows.map((r) => r.id)).toEqual(['fresh']);
    first.error(new Error('late'));
    expect(c.loadError).toBe('');
    c.ngOnDestroy();
  });

  it('ignores a stale error response', () => {
    const first = new Subject<BookingListView>();
    service.list.mockReturnValueOnce(first);
    const c = create();
    service.list.mockReturnValue(of(view([row('fresh')])));
    c.load();
    first.error(new Error('late'));
    expect(c.loadError).toBe('');
    expect(c.rows.map((r) => r.id)).toEqual(['fresh']);
    c.ngOnDestroy();
  });

  it('selecting the current tab does nothing; another tab reloads from page one', () => {
    const c = create();
    service.list.mockClear();
    c.selectTab('All');
    expect(service.list).not.toHaveBeenCalled();
    c.page = 3;
    c.selectTab('Cancelled');
    expect(service.list).toHaveBeenCalledWith(1, 10, expect.objectContaining({ status: 'Cancelled' }));
    c.ngOnDestroy();
  });

  it('shows the status column only on the All tab', () => {
    const c = create();
    const withStatus = c.columns.length;
    c.selectTab('Failed');
    expect(c.columns.length).toBe(withStatus - 1);
    c.ngOnDestroy();
  });

  it('applies valid filters, holds back a reversed range', () => {
    const c = create();
    service.list.mockClear();
    c.filter = { ...c.filter, fromDate: '2026-10-01', toDate: '2026-10-10' };
    c.filtersChanged();
    expect(service.list).toHaveBeenCalledTimes(1);
    c.filter = { ...c.filter, fromDate: '2026-10-20' };
    expect(c.dateRangeInvalid).toBe(true);
    c.filtersChanged();
    expect(service.list).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('detects active filters', () => {
    const c = create();
    expect(c.hasActiveFilters).toBe(false);
    for (const patch of [{ query: 'x' }, { fromDate: '2026-01-01' }, { toDate: '2026-01-01' }, { travelClass: 'SL' }, { paymentStatus: 'Paid' }]) {
      c.filter = { ...c.filter, ...patch };
      expect(c.hasActiveFilters).toBe(true);
      c.clearFilters();
      expect(c.hasActiveFilters).toBe(false);
    }
    c.ngOnDestroy();
  });

  it('pages and resizes', () => {
    const c = create();
    c.changePage(3);
    expect(service.list).toHaveBeenLastCalledWith(3, 10, expect.anything());
    c.changePageSize(50);
    expect(service.list).toHaveBeenLastCalledWith(1, 50, expect.anything());
    c.ngOnDestroy();
  });

  it('trims and debounces the search and ignores unchanged text', () => {
    const c = create();
    service.list.mockClear();
    c.onSearch('  abc ');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS + 1);
    expect(service.list).toHaveBeenCalledTimes(1);
    expect(c.filter.query).toBe('abc');
    c.onSearch('abc');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS + 1);
    expect(service.list).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
    c.onSearch('zzz');
    vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS + 1);
    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('exports the csv, announcing the file name, and blocks a second export', () => {
    const pending = new Subject<string>();
    service.exportCsv.mockReturnValue(pending);
    const c = create();
    c.exportCsv();
    expect(c.exporting).toBe(true);
    c.exportCsv();
    expect(service.exportCsv).toHaveBeenCalledTimes(1);
    pending.next('bookings.csv');
    expect(c.exporting).toBe(false);
    expect(notifier.success).toHaveBeenCalledWith('adminTrainBookings.toast.exported');
    c.ngOnDestroy();
  });

  it('reports an export failure', () => {
    service.exportCsv.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.exportCsv();
    expect(c.exporting).toBe(false);
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainBookings.exportError');
    c.ngOnDestroy();
  });

  it('opens a booking at the top, and returns scroll and focus when closed', () => {
    const scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const button = document.createElement('button');
    document.body.appendChild(button);
    button.focus();
    const focus = vi.spyOn(button, 'focus');
    const c = create();
    const target = c.rows[0];
    c.open(target);
    expect(c.selected).toBe(target);
    expect(scroll).toHaveBeenCalledWith({ top: 0 });
    c.closeDrawer();
    expect(c.selected).toBeNull();
    vi.runAllTimers();
    expect(scroll).toHaveBeenCalledTimes(2);
    expect(focus).toHaveBeenCalledWith({ preventScroll: true });
    button.remove();
    scroll.mockRestore();
    c.ngOnDestroy();
  });

  it('opens without a focusable element and closes without throwing', () => {
    const scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const active = vi.spyOn(document, 'activeElement', 'get').mockReturnValue(null);
    const c = create();
    c.open(c.rows[0]);
    c.closeDrawer();
    expect(() => vi.runAllTimers()).not.toThrow();
    active.mockRestore();
    scroll.mockRestore();
    c.ngOnDestroy();
  });

  it('reloads when the drawer changed the booking, and swaps a refreshed row in place', () => {
    const c = create();
    service.list.mockClear();
    c.onChanged();
    expect(service.list).toHaveBeenCalledTimes(1);
    const fresh = row('a', { amount: { code: 'INR', value: 999 } });
    c.onDetailRefreshed(fresh);
    expect(c.selected).toBe(fresh);
    expect(c.rows[0]).toBe(fresh);
    expect(c.rows[1].id).toBe('b');
    c.ngOnDestroy();
  });

  it('labels statuses, payments and tabs with fallbacks', () => {
    const c = create();
    expect(c.statusLabel(null)).toBe('');
    expect(c.statusLabel('Confirmed')).toBe('adminTrainBookings.enums.status.Confirmed');
    expect(c.statusLabel('Weird')).toBe('Weird');
    expect(c.paymentLabel(null)).toBe('');
    expect(c.paymentLabel('Mystery')).toBe('Mystery');
    expect(c.tabLabel('Confirmed')).toBe('adminTrainBookings.enums.status.Confirmed');
    c.ngOnDestroy();
  });

  describe('column renderers', () => {
    const render = (c: TrainAdminBookings, key: string, r: TrainBooking) => c.columns.find((col) => col.key === key)!.render!(r);

    it('formats a full booking', () => {
      const c = create();
      const r = row('a');
      expect(render(c, 'userName', r)).toBe('Asha · 999');
      expect(render(c, 'route', r)).toBe('PUNE → BCT');
      expect(render(c, 'trainNumber', r)).toBe('12345 Express');
      expect(render(c, 'journeyDate', r)).toBe('d:2026-11-01');
      expect(render(c, 'travelClass', r)).toBe('SL · adminTrainBookings.km');
      expect(render(c, 'pnr', r)).toBe('P1 · a');
      expect(render(c, 'amount', r)).toContain('500');
      expect(render(c, 'paymentStatus', r)).not.toBe('');
      expect(render(c, 'bookingStatus', r)).toBe('adminTrainBookings.enums.status.Confirmed');
      c.ngOnDestroy();
    });

    it('falls back for missing values', () => {
      const c = create();
      const r = row('z', { userName: null, userPhone: null, from: null, to: null, trainNumber: null, trainName: null, journeyDate: null, travelClass: null, distance: null, pnr: null, amount: null });
      expect(render(c, 'userName', r)).toBe('adminShared.fields.none');
      expect(render(c, 'route', r)).toBe(' → ');
      expect(render(c, 'trainNumber', r)).toBe('');
      expect(render(c, 'journeyDate', r)).toBe('adminShared.fields.none');
      expect(render(c, 'travelClass', r)).toBe('');
      expect(render(c, 'pnr', r)).toBe('adminShared.fields.none · z');
      expect(render(c, 'amount', r)).toBe('adminShared.fields.none');
      c.ngOnDestroy();
    });
  });
});
