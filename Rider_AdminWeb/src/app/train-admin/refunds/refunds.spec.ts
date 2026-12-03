import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TrainBooking } from '../bookings/bookings.models';
import { RefundActionsService } from './refund-actions.service';
import { TrainAdminRefunds } from './refunds';
import { TrainRefundsService } from './refunds.service';

function booking(id: string, over: Partial<TrainBooking> = {}): TrainBooking {
  return partial<TrainBooking>({
    id, pnr: `PNR${id}`, userName: `User ${id}`, userPhone: '9000000000', amount: { code: 'INR', value: 500 }, refundAmount: { code: 'INR', value: 400 }, refundedAmount: { code: 'INR', value: 0 },
    refundStatus: 'PENDING', paymentStatus: 'captured', bookingStatus: 'Cancelled', bookingDate: '2026-10-01T10:00:00Z',
    refundedAt: null, refundFlaggedAt: null, refundEligible: true, ...over,
  });
}

describe('TrainAdminRefunds', () => {
  const service = { list: vi.fn(), syncAll: vi.fn(), syncOne: vi.fn(), refundPayment: vi.fn(), refundCancellation: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn() };
  const notifier = { success: vi.fn(), info: vi.fn() };
  let canManage: boolean;

  beforeEach(() => {
    vi.useFakeTimers();
    canManage = true;
    service.list.mockReset().mockReturnValue(of([booking('1'), booking('2', { refundStatus: 'REFUNDED', refundFlaggedAt: '2026-10-02T00:00:00Z' })]));
    service.syncAll.mockReset().mockReturnValue(of({ updated: 3 }));
    service.syncOne.mockReset().mockReturnValue(of(booking('1')));
    service.refundCancellation.mockReset().mockReturnValue(of({ status: 'REFUNDED', message: '' }));
    errors.notify.mockClear();
    notifier.success.mockClear();
    notifier.info.mockClear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainRefundsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: AuthService, useValue: { canAccess: () => canManage } },
        RefundActionsService,
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminRefunds {
    const c = createInContext(TrainAdminRefunds);
    c.ngOnInit();
    return c;
  }

  it('loads rows, counts the stat cards and searches client side', () => {
    const c = create();
    expect(c.all).toHaveLength(2);
    expect(c.statCards.map((s) => s.value)[0]).toBe(2);
    expect(c.statCards.some((s) => s.value === 1)).toBe(true);
    expect(c.capped).toBe(false);
    expect(c.hasFilters).toBe(false);
    c.query = 'pnr2';
    expect(c.rows.map((r) => r.id)).toEqual(['2']);
    expect(c.hasFilters).toBe(true);
    expect(c.emptyKey).toBe('adminTrainRefunds.emptySearch');
    c.clearFilters();
    expect(c.query).toBe('');
    expect(service.list).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('shows the error and empties the list when loading fails; empty key without rows', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.loadError).toBe('failed');
    expect(c.all).toEqual([]);
    expect(c.emptyKey).toBe('adminTrainRefunds.empty');
    expect(c.canManage).toBe(true);
    canManage = false;
    expect(c.canManage).toBe(false);
  });

  it('syncs all, once at a time, and reports failure', () => {
    const c = create();
    c.syncAll();
    expect(notifier.success).toHaveBeenCalled();
    expect(service.list).toHaveBeenCalledTimes(2);
    service.syncAll.mockReturnValue(throwError(() => new Error('x')));
    c.syncAll();
    expect(errors.notify).toHaveBeenCalled();
    expect(c.syncingAll).toBe(false);
    c.syncingAll = true;
    c.syncAll();
    expect(service.syncAll).toHaveBeenCalledTimes(2);
  });

  it('syncs one row, ignores a second click while busy and reports failure', () => {
    const c = create();
    c.syncOne(c.all[0]);
    expect(service.syncOne).toHaveBeenCalledWith('1');
    expect(c.busyId).toBe('');
    service.syncOne.mockReturnValue(throwError(() => new Error('x')));
    c.syncOne(c.all[0]);
    expect(errors.notify).toHaveBeenCalled();
    c.busyId = 'x';
    c.syncOne(c.all[0]);
    expect(service.syncOne).toHaveBeenCalledTimes(2);
  });

  it('refunds after confirmation: success, info for already refunded, failure', () => {
    const c = create();
    c.runRefund();
    expect(service.refundCancellation).not.toHaveBeenCalled();
    c.refund(c.all[0]);
    expect(c.pendingRefund).toBe(c.all[0]);
    c.runRefund();
    expect(service.refundCancellation).toHaveBeenCalledWith('1');
    expect(notifier.success).toHaveBeenCalled();
    expect(c.pendingRefund).toBeNull();

    service.refundCancellation.mockReturnValue(of({ status: 'ALREADY_REFUNDED', message: 'done before' }));
    c.refund(c.all[0]);
    c.runRefund();
    expect(notifier.info).toHaveBeenCalledWith('done before');

    service.refundCancellation.mockReturnValue(throwError(() => new Error('x')));
    c.refund(c.all[0]);
    c.runRefund();
    expect(errors.notify).toHaveBeenCalled();
    expect(c.pendingRefund).not.toBeNull();
    c.busyId = 'z';
    c.refund(c.all[1]);
    expect(c.pendingRefund).toBe(c.all[0]);
  });

  it('knows which rows can be refunded or synced', () => {
    const c = create();
    expect(c.canRefund(c.all[0])).toBe(true);
    expect(c.canRefund(c.all[1])).toBe(false);
    expect(c.canSync(c.all[0])).toBe(true);
    expect(c.canSync(c.all[1])).toBe(false);
  });

  it('opens a detail view with sections and closes it again', () => {
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const c = create();
    c.open(c.all[0]);
    expect(c.selected).toBe(c.all[0]);
    expect(c.detailRows.length).toBeGreaterThan(5);
    expect(c.detailSections.length).toBeGreaterThan(0);
    expect(c.detailTitle).toBe('adminTrainRefunds.drawer.title');
    c.closeDetail();
    vi.runAllTimers();
    expect(c.selected).toBeNull();
    vi.restoreAllMocks();
  });

  it('formats labels, tones and cells', () => {
    const c = create();
    expect(c.refundLabel(null)).toBe('');
    expect(c.refundLabel('MYSTERY')).toBe('MYSTERY');
    expect(c.paymentLabel('MYSTERY')).toBe('MYSTERY');
    expect(c.statusLabel('MYSTERY')).toBe('MYSTERY');
    expect(c.money(null)).toBe('');
    expect(c.money(1500)).toContain('1,500');
    expect(c.money({ code: 'USD', value: 1500 })).toContain('
    expect(c.refundTone('PENDING')).toBeTruthy();
    expect(c.paymentTone('captured')).toBeTruthy();
    expect(c.statusTone('Cancelled')).toBeTruthy();
    const row = booking('9', { userName: null, pnr: null, bookingDate: 'not-a-date' });
    for (const col of c.columns) expect(typeof col.render?.(row)).toBe('string');
    expect(c.columns.find((x) => x.key === 'pnr')?.render?.(row)).toContain('adminShared.fields.none');
  });

  it('ignores a stale load response', () => {
    const c = create();
    const seqBefore = service.list.mock.calls.length;
    c.load();
    c.load();
    expect(service.list.mock.calls.length).toBe(seqBefore + 2);
  });
});
);
    expect(c.refundTone('PENDING')).toBeTruthy();
    expect(c.paymentTone('captured')).toBeTruthy();
    expect(c.statusTone('Cancelled')).toBeTruthy();
    const row = booking('9', { userName: null, pnr: null, bookingDate: 'not-a-date' });
    for (const col of c.columns) expect(typeof col.render?.(row)).toBe('string');
    expect(c.columns.find((x) => x.key === 'pnr')?.render?.(row)).toContain('adminShared.fields.none');
  });

  it('ignores a stale load response', () => {
    const c = create();
    const seqBefore = service.list.mock.calls.length;
    c.load();
    c.load();
    expect(service.list.mock.calls.length).toBe(seqBefore + 2);
  });
});
