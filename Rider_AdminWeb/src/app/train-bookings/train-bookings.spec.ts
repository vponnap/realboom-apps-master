import { ChangeDetectorRef } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { TrainBookings } from './train-bookings';

type Rec = Record<string, unknown>;

const booking = (id: string, over: Rec = {}): Rec => ({
  clientTransactionId: `TX-${id}`,
  userId: `user-${id}`,
  trainNo: '12345',
  trainName: 'Express',
  journeyDate: '2026-11-01',
  fromStn: 'PUNE',
  toStn: 'MUMBAI',
  jClass: 'SL',
  jClassName: 'Sleeper',
  irctcBookingStatus: 'CONFIRMED',
  pnrNumber: `PNR${id}`,
  totalFare: '500.50',
  passengers: [{ name: 'Asha', mobile: '99999' }],
  payment: { status: 'SUCCESS', amount: '500.50' },
  ...over,
});

describe('TrainBookings', () => {
  const http = { get: vi.fn() };
  const cdr = { detectChanges: vi.fn() };

  beforeEach(() => {
    http.get.mockReset().mockReturnValue(of({ object: { bookings: [booking('1'), booking('2', { irctcBookingStatus: 'payment_pending', pnrNumber: undefined, totalFare: undefined, payment: undefined, passengers: [{ email: 'b@x.com' }] }), booking('3', { irctcBookingStatus: 'PAYMENT_FAILED', passengers: undefined, payment: undefined, localPaymentStatus: 'FAILED' })] } }));
    cdr.detectChanges.mockReset();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  function create(): TrainBookings {
    const c = new TrainBookings(http as unknown as HttpClient, cdr as unknown as ChangeDetectorRef, TestBed.inject(TranslateService));
    c.ngOnInit();
    return c;
  }

  it('loads bookings from the admin endpoint on init', () => {
    const c = create();
    expect(http.get).toHaveBeenCalledTimes(1);
    expect(String(http.get.mock.calls[0][0])).toMatch(/\/irctc\/booking\/admin\/bookings$/);
    expect(c.bookings).toHaveLength(3);
    expect(c.filtered).toHaveLength(3);
    expect(c.isLoading).toBe(false);
    expect(c.hasError).toBe(false);
    expect(c.lastUpdated).toBeInstanceOf(Date);
    expect(c.columns).toHaveLength(7);
  });

  it('reads the bookings array from the top level too, and tolerates an empty response', () => {
    http.get.mockReturnValue(of({ bookings: [booking('1')] }));
    expect(create().bookings).toHaveLength(1);
    http.get.mockReturnValue(of({}));
    expect(create().bookings).toEqual([]);
  });

  it('shows an error state when loading fails', () => {
    http.get.mockReturnValue(throwError(() => new Error('down')));
    const c = create();
    expect(c.hasError).toBe(true);
    expect(c.bookings).toEqual([]);
    expect(c.filtered).toEqual([]);
    expect(c.isLoading).toBe(false);
  });

  it('counts statuses and sums confirmed revenue', () => {
    const c = create();
    expect(c.confirmedCount).toBe(1);
    expect(c.pendingCount).toBe(1);
    expect(c.failedCount).toBe(1);
    expect(c.totalRevenue).toBe('₹500.50');
    c.bookings = [booking('x', { totalFare: undefined, payment: { amount: '10' } }), booking('y', { totalFare: undefined, payment: undefined })];
    expect(c.totalRevenue).toBe('₹10.00');
  });

  it('builds stat cards from the counts', () => {
    const cards = create().statCards;
    expect(cards.map((x) => x.value)).toEqual([3, '1 / 3', 1, '₹500.50']);
    expect(cards[0].label).toBe('trainBookings.stats.totalBookings');
  });

  it('filters by status tab and by search text across passenger and booking fields', () => {
    const c = create();
    c.setStatus('CONFIRMED');
    expect(c.filtered.map((b) => b.pnrNumber)).toEqual(['PNR1']);
    c.setStatus('ALL');
    c.search = '  b@x.com ';
    c.applyFilters();
    expect(c.filtered).toHaveLength(1);
    c.search = 'express';
    c.applyFilters();
    expect(c.filtered).toHaveLength(3);
    c.search = 'nomatch';
    c.applyFilters();
    expect(c.filtered).toHaveLength(0);
    c.clearFilters();
    expect(c.search).toBe('');
    expect(c.status).toBe('ALL');
    expect(c.filtered).toHaveLength(3);
  });

  it('paginates the filtered rows within bounds', () => {
    const many = Array.from({ length: 25 }, (_, i) => booking(String(i)));
    http.get.mockReturnValue(of({ bookings: many }));
    const c = create();
    expect(c.totalPages).toBe(2);
    expect(c.paginatedFiltered).toHaveLength(20);
    c.onPage(2);
    expect(c.page).toBe(2);
    expect(c.paginatedFiltered).toHaveLength(5);
    c.onPage(3);
    c.onPage(0);
    expect(c.page).toBe(2);
    c.onPageSize(10);
    expect(c.page).toBe(1);
    expect(c.totalPages).toBe(3);
  });

  it('has a single page when nothing matches', () => {
    http.get.mockReturnValue(of({ bookings: [] }));
    expect(create().totalPages).toBe(1);
  });

  it('exposes passenger, payment status and amount fallbacks', () => {
    const c = create();
    const [one, two, three] = c.bookings;
    expect(c.passenger(one).name).toBe('Asha');
    expect(c.passenger(three)).toEqual({});
    expect(c.paymentStatus(one)).toBe('SUCCESS');
    expect(c.paymentStatus(three)).toBe('FAILED');
    expect(c.paymentStatus({})).toBe('—');
    expect(c.totalAmount(one)).toBe('500.50');
    expect(c.totalAmount({ payment: { amount: '7' } })).toBe('7');
    expect(c.totalAmount(two)).toBe('0.00');
  });

  describe('column renderers', () => {
    const render = (c: TrainBookings, key: string, row: object) => c.columns.find((col) => col.key === key)!.render!(row);

    it('formats a full booking', () => {
      const c = create();
      const b = c.bookings[0];
      expect(render(c, 'userId', b)).toBe('Asha · 99999');
      expect(render(c, 'trainNo', b)).toBe('12345 · Express (Sleeper)');
      expect(render(c, 'journeyDate', b)).toBe('PUNE → MUMBAI · 2026-11-01');
      expect(render(c, 'pnrNumber', b)).toBe('PNR1');
      expect(render(c, 'irctcBookingStatus', b)).toBe('SUCCESS · CONFIRMED');
      expect(render(c, 'totalFare', b)).toBe('₹ 500.50');
      expect(render(c, 'clientTransactionId', b)).toBe('TX-1');
    });

    it('falls back to placeholders and alternate fields', () => {
      const c = create();
      expect(render(c, 'userId', {})).toBe('— · —');
      expect(render(c, 'userId', { userId: 'u9', passengers: [{ email: 'e@x' }] })).toBe('u9 · e@x');
      expect(render(c, 'trainNo', { jClass: 'SL' })).toBe('— · — (SL)');
      expect(render(c, 'trainNo', {})).toBe('— · — (—)');
      expect(render(c, 'journeyDate', {})).toBe('— → — · —');
      expect(render(c, 'pnrNumber', {})).toBe('—');
      expect(render(c, 'irctcBookingStatus', {})).toBe('— · —');
      expect(render(c, 'totalFare', {})).toBe('₹ 0.00');
      expect(render(c, 'clientTransactionId', {})).toBe('—');
    });
  });
});
