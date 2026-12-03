import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, pageOf, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminTdr } from './tdr';
import { TdrBooking, TdrFiling } from './tdr.models';
import { TrainTdrService } from './tdr.service';

const booking = (over: Partial<TdrBooking> = {}): TdrBooking =>
  partial<TdrBooking>({ id: 'b1', pnr: '123', userName: 'Asha', userPhone: '90', amount: { code: 'INR', value: 100 }, bookingStatus: 'Confirmed', bookingDate: '2026-10-01T10:00:00Z', refundStatus: 'pending', ...over });
const filing = (over: Partial<TdrFiling> = {}): TdrFiling =>
  partial<TdrFiling>({ id: 1, bookingId: 7, clientTxnId: null, tdrReference: 'T1', reasonIndex: '2', remarks: 'late', status: 'FILED', refundAmount: { code: 'INR', value: 50 }, filedBy: 'ops', createdAt: '2026-10-01T10:00:00Z', ...over });

describe('TrainAdminTdr', () => {
  const service = { pending: vi.fn(), filings: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    service.pending.mockReset().mockReturnValue(of([booking()]));
    service.filings.mockReset().mockReturnValue(of(pageOf([filing()], 45, 1, 20)));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainTdrService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  function create(): TrainAdminTdr {
    const c = createInContext(TrainAdminTdr);
    c.ngOnInit();
    return c;
  }

  it('loads pending bookings and the first filings page', () => {
    const c = create();
    expect(c.rows).toHaveLength(1);
    expect(c.filings).toHaveLength(1);
    expect(c.filingsTotal).toBe(45);
    expect(c.filingsHasMore).toBe(true);
    expect(c.limitReached).toBe(false);
    expect(service.filings).toHaveBeenCalledWith(1, 20, undefined);
    c.ngOnDestroy();
  });

  it('shows errors for both lists', () => {
    service.pending.mockReturnValue(throwError(() => new Error('x')));
    service.filings.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.filingsError).toBe('failed');
    expect(c.loading).toBe(false);
    expect(c.filingsLoading).toBe(false);
  });

  it('filters by status, pages and resizes', () => {
    const c = create();
    c.onFilingStatus('FILED');
    expect(service.filings).toHaveBeenLastCalledWith(1, 20, 'FILED');
    c.onFilingsPage(3);
    expect(service.filings).toHaveBeenLastCalledWith(3, 20, 'FILED');
    c.onFilingsPageSize(50);
    expect(c.filingsPage).toBe(1);
    expect(service.filings).toHaveBeenLastCalledWith(1, 50, 'FILED');
  });

  it('translates codes with raw-code fallback and maps tones', () => {
    const c = create();
    expect(c.filingLabel(null)).toBe('');
    expect(c.filingLabel('UNKNOWN')).toBe('UNKNOWN');
    expect(c.statusLabel(null)).toBe('');
    expect(c.statusLabel('UNKNOWN')).toBe('UNKNOWN');
    expect(c.filingLabel('FILED')).toBeTruthy();
    expect(c.filingTone('FILED')).toBeTruthy();
    expect(c.bookingTone('Confirmed')).toBeTruthy();
    expect(c.refundTone('pending')).toBeTruthy();
    expect(c.refundTone(null)).toBeTruthy();
    expect(c.user(booking({ userName: null }))).toBe('90');
    expect(c.user(booking({ userName: null, userPhone: null }))).toBe('');
  });

  it('renders every column, with fallbacks for missing values', () => {
    const c = create();
    const empty = booking({ pnr: null, userName: null, userPhone: null, bookingDate: null, amount: null, refundStatus: null });
    for (const col of c.bookingColumns) {
      expect(typeof col.render?.(booking())).toBe('string');
      expect(typeof col.render?.(empty)).toBe('string');
    }
    const bare = filing({ tdrReference: null, clientTxnId: null, reasonIndex: null, remarks: null, refundAmount: null, filedBy: null, createdAt: 'bad' });
    for (const col of c.filingColumns) {
      expect(typeof col.render?.(filing())).toBe('string');
      expect(typeof col.render?.(bare)).toBe('string');
    }
    expect(c.filingColumns.find((x) => x.key === 'clientTxnId')?.render?.(bare)).toBe('7');
  });
});
