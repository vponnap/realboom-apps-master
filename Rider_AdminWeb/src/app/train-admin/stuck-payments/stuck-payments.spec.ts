import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TrainBooking } from '../bookings/bookings.models';
import { RefundActionsService } from '../refunds/refund-actions.service';
import { TrainRefundsService } from '../refunds/refunds.service';
import { TrainAdminStuckPayments } from './stuck-payments';

function booking(id: string, over: Partial<TrainBooking> = {}): TrainBooking {
  return partial<TrainBooking>({
    id, pnr: null, userName: 'Asha', userPhone: '9000000000', amount: { code: 'INR', value: 250 }, refundAmount: null, refundStatus: null,
    paymentStatus: 'captured', bookingStatus: 'Failed', bookingDate: '2026-10-01T10:00:00Z', transactionId: null, razorpayPaymentId: 'pay_1', ...over,
  });
}

describe('TrainAdminStuckPayments', () => {
  const service = { stuck: vi.fn(), syncOne: vi.fn(), refundPayment: vi.fn(), refundCancellation: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn() };
  const notifier = { success: vi.fn(), info: vi.fn() };

  beforeEach(() => {
    service.stuck.mockReset().mockReturnValue(of([booking('1'), booking('2', { refundStatus: 'REFUNDED', amount: null })]));
    service.syncOne.mockReset().mockReturnValue(of(booking('1')));
    service.refundPayment.mockReset().mockReturnValue(of({ status: 'REFUNDED', message: 'refunded' }));
    errors.notify.mockClear();
    notifier.success.mockClear();
    notifier.info.mockClear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainRefundsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: AuthService, useValue: { canAccess: () => true } },
        RefundActionsService,
      ],
    });
  });

  function create(): TrainAdminStuckPayments {
    const c = createInContext(TrainAdminStuckPayments);
    c.ngOnInit();
    return c;
  }

  it('loads stuck payments and derives totals, stat cards and search', () => {
    const c = create();
    expect(c.all).toHaveLength(2);
    expect(c.totalAmount).toEqual({ code: 'INR', value: 250 });
    expect(c.refundableCount).toBe(1);
    expect(c.statCards.length).toBeGreaterThan(0);
    expect(c.canManage).toBe(true);
    expect(c.capped).toBe(false);
    c.query = 'nomatch';
    expect(c.rows).toEqual([]);
    expect(c.hasFilters).toBe(true);
    expect(c.emptyKey).toBe('adminTrainStuck.emptySearch');
    c.clearFilters();
    expect(c.hasFilters).toBe(false);
    c.ngOnDestroy();
  });

  it('reports a load failure', () => {
    service.stuck.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.loadError).toBe('failed');
    expect(c.emptyKey).toBe('adminTrainStuck.empty');
  });

  it('re-checks a booking and guards against double clicks and errors', () => {
    const c = create();
    c.recheck(c.all[0]);
    expect(service.syncOne).toHaveBeenCalledWith('1');
    expect(notifier.success).toHaveBeenCalled();
    service.syncOne.mockReturnValue(throwError(() => new Error('x')));
    c.recheck(c.all[0]);
    expect(errors.notify).toHaveBeenCalled();
    c.busyId = 'b';
    c.recheck(c.all[0]);
    expect(service.syncOne).toHaveBeenCalledTimes(2);
  });

  it('refunds the payment after confirmation (success, info, failure)', () => {
    const c = create();
    c.runRefund();
    expect(service.refundPayment).not.toHaveBeenCalled();
    c.resolve(c.all[0]);
    expect(c.canResolve(c.all[0])).toBe(true);
    expect(c.canResolve(c.all[1])).toBe(false);
    c.runRefund();
    expect(service.refundPayment).toHaveBeenCalledWith('1');
    expect(notifier.success).toHaveBeenCalledWith('refunded');
    service.refundPayment.mockReturnValue(of({ status: 'ALREADY_REFUNDED', message: '' }));
    c.resolve(c.all[0]);
    c.runRefund();
    expect(notifier.info).toHaveBeenCalled();
    service.refundPayment.mockReturnValue(throwError(() => new Error('x')));
    c.resolve(c.all[0]);
    c.runRefund();
    expect(errors.notify).toHaveBeenCalled();
    c.busyId = 'q';
    c.resolve(c.all[1]);
    expect(c.pendingRefund).toBe(c.all[0]);
  });

  it('formats cells and labels', () => {
    const c = create();
    expect(c.money(12)).toContain('12');
    expect(c.money({ code: 'INR', value: 12 })).toContain('12');
    expect(c.paymentLabel(null)).toBe('');
    expect(c.paymentLabel('weird')).toBe('weird');
    expect(c.statusLabel('weird')).toBe('weird');
    expect(c.paymentTone('captured')).toBeTruthy();
    expect(c.statusTone('Failed')).toBeTruthy();
    const row = booking('3', { userName: null, bookingDate: 'garbage', transactionId: 'tx', amount: { code: 'INR', value: 5 } });
    for (const col of c.columns) expect(typeof col.render?.(row)).toBe('string');
    expect(c.columns.find((x) => x.key === 'transactionId')?.render?.(row)).toBe('tx');
    expect(c.columns.find((x) => x.key === 'transactionId')?.render?.(booking('4'))).toBe('pay_1');
    expect(c.columns.find((x) => x.key === 'bookingDate')?.render?.(booking('5', { bookingDate: null }))).toBe('');
  });
});
