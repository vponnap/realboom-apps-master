import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { TranslateModule } from '@ngx-translate/core';
import { RouDatePipe } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { RouTimezoneService } from 'rou-shared-lib';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { RECONCILIATION_REFRESH_MS } from './reconciliation.constants';
import { TrainAdminReconciliation } from './reconciliation';
import { TrainReconciliationService } from './reconciliation.service';

describe('TrainAdminReconciliation', () => {
  const service = {
    status: vi.fn(),
    pending: vi.fn(),
    queue: vi.fn(),
    unverified: vi.fn(),
    retry: vi.fn(),
    start: vi.fn(),
    stop: vi.fn(),
  };

  beforeEach(async () => {
    Object.values(service).forEach((m) => m.mockReset());
    service.status.mockReturnValue(of({ running: true, enabled: true, paused: false, checkIntervalMs: 30000, batchSize: 20 }));
    service.pending.mockReturnValue(of([{ bookingId: 1, pnr: null, capturedAt: null, amount: { code: 'INR', value: 10 } }]));
    service.queue.mockReturnValue(of({ items: [], total: 0, page: 1, pageSize: 50 }));
    service.unverified.mockReturnValue(of([]));
    await TestBed.configureTestingModule({
      declarations: [TrainAdminReconciliation],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), SharedUiModule, RouDatePipe],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: TrainReconciliationService, useValue: service },
        { provide: ApiErrorService, useValue: { messageFor: () => 'err', notify: () => 'err' } },
        { provide: AuthService, useValue: { canAccess: () => true } },
        { provide: NotificationService, useValue: { success: () => undefined, info: () => undefined, error: () => undefined } },
      ],
    }).compileComponents();
  });

  it('loads status and the awaiting list on init, other tabs lazily', () => {
    const fixture = TestBed.createComponent(TrainAdminReconciliation);
    fixture.detectChanges();
    expect(service.status).toHaveBeenCalledTimes(1);
    expect(service.pending).toHaveBeenCalledTimes(1);
    expect(service.queue).not.toHaveBeenCalled();
    fixture.componentInstance.selectTab('queue');
    expect(service.queue).toHaveBeenCalledWith('PENDING', 1, 50);
    expect(fixture.componentInstance.intervalLabelSeconds).toBe(30);
  });

  it('polls only while auto-refresh is on and stops on destroy', () => {
    vi.useFakeTimers();
    try {
      const fixture = TestBed.createComponent(TrainAdminReconciliation);
      fixture.detectChanges();
      vi.advanceTimersByTime(RECONCILIATION_REFRESH_MS * 3);
      expect(service.status).toHaveBeenCalledTimes(1);

      fixture.componentInstance.setAutoRefresh(true);
      vi.advanceTimersByTime(RECONCILIATION_REFRESH_MS * 2);
      expect(service.status).toHaveBeenCalledTimes(3);

      fixture.componentInstance.setAutoRefresh(false);
      vi.advanceTimersByTime(RECONCILIATION_REFRESH_MS * 2);
      expect(service.status).toHaveBeenCalledTimes(3);

      fixture.componentInstance.setAutoRefresh(true);
      fixture.destroy();
      vi.advanceTimersByTime(RECONCILIATION_REFRESH_MS * 2);
      expect(service.status).toHaveBeenCalledTimes(3);
    } finally {
      vi.useRealTimers();
    }
  });

  it('retries one booking, remembers the outcome and reloads the tab', () => {
    service.retry.mockReturnValue(of({ bookingId: 1, result: 'CONFIRMED', status: 'SUCCESS', reconciliationStatus: 'COMPLETED', notes: 'ok' }));
    const fixture = TestBed.createComponent(TrainAdminReconciliation);
    fixture.detectChanges();
    fixture.componentInstance.retry(1);
    expect(service.retry).toHaveBeenCalledWith(1);
    expect(fixture.componentInstance.lastOutcome?.result).toBe('CONFIRMED');
    expect(fixture.componentInstance.retryingId).toBeNull();
    expect(service.pending).toHaveBeenCalledTimes(2);
  });

  it('pauses via stop() only after the inline confirmation when the job is running', () => {
    service.stop.mockReturnValue(of({ message: 'paused', running: false }));
    const fixture = TestBed.createComponent(TrainAdminReconciliation);
    fixture.detectChanges();
    fixture.componentInstance.toggleJob();
    expect(fixture.componentInstance.confirmingToggle).toBe(true);
    expect(service.stop).not.toHaveBeenCalled();
    fixture.componentInstance.confirmToggle();
    expect(fixture.componentInstance.confirmingToggle).toBe(false);
    expect(service.stop).toHaveBeenCalledTimes(1);
    expect(service.start).not.toHaveBeenCalled();
  });

  function create() {
    const fixture = TestBed.createComponent(TrainAdminReconciliation);
    fixture.detectChanges();
    const notifier = TestBed.inject(NotificationService);
    const errors = TestBed.inject(ApiErrorService);
    return {
      c: fixture.componentInstance,
      info: vi.spyOn(notifier, 'info'),
      success: vi.spyOn(notifier, 'success'),
      notify: vi.spyOn(errors, 'notify'),
    };
  }

  afterEach(() => vi.restoreAllMocks());

  it('shows a status error and a load error without losing the page', () => {
    service.status.mockReturnValue(throwError(() => new Error('x')));
    service.pending.mockReturnValue(throwError(() => new Error('x')));
    const { c } = create();
    expect(c.statusError).toBe('err');
    expect(c.loadError).toBe('err');
    expect(c.loading).toBe(false);
    expect(c.tabCount('pending')).toBeNull();
    expect(c.countText('pending')).toBe('—');
  });

  it('loads the unverified tab and counts rows per tab', () => {
    service.unverified.mockReturnValue(of([{ bookingId: 5 }, { bookingId: 6 }]));
    service.queue.mockReturnValue(of({ items: [{ bookingId: 1, reconciliationStatus: 'MANUAL_REVIEW' }, { bookingId: 2, reconciliationStatus: 'PENDING' }], total: 42, page: 1, pageSize: 50 }));
    const { c } = create();
    expect(c.tabCount('pending')).toBe(1);
    expect(c.shownCount).toBe(1);
    c.selectTab('queue');
    expect(c.tabCount('queue')).toBe(42);
    expect(c.shownCount).toBe(2);
    c.manualReviewOnly = true;
    expect(c.queueRows.map((q) => q.bookingId)).toEqual([1]);
    expect(c.shownCount).toBe(1);
    expect(c.queueHasMore).toBe(false);
    c.queueTotal = 500;
    expect(c.queueHasMore).toBe(true);
    c.selectTab('unverified');
    c.selectTab('unverified');
    expect(service.unverified).toHaveBeenCalledTimes(1);
    expect(c.tabCount('unverified')).toBe(2);
    expect(c.shownCount).toBe(2);
    expect(c.emptyKey).toBe('adminTrainRecon.unverified.empty');
    expect(c.statCards.map((x) => x.value)).toEqual(['1', '500', '2']);
    expect(c.tabLabelKey('queue')).toBe('adminTrainRecon.tabs.queue');
  });

  it('reports a failing queue and unverified load', () => {
    service.queue.mockReturnValue(throwError(() => new Error('x')));
    service.unverified.mockReturnValue(throwError(() => new Error('x')));
    const { c } = create();
    c.selectTab('queue');
    expect(c.loadError).toBe('err');
    c.selectTab('unverified');
    expect(c.loadError).toBe('err');
    expect(c.loading).toBe(false);
  });

  it('reloads the queue from page one on filter and size changes, and pages', () => {
    const { c } = create();
    c.selectTab('queue');
    c.queuePage = 3;
    c.queueStatus = 'FAILED';
    c.queueFilterChanged();
    expect(service.queue).toHaveBeenLastCalledWith('FAILED', 1, 50);
    c.changeQueuePage(2);
    expect(service.queue).toHaveBeenLastCalledWith('FAILED', 2, 50);
    c.changeQueuePageSize(100);
    expect(c.queuePage).toBe(1);
    expect(service.queue).toHaveBeenLastCalledWith('FAILED', 1, 100);
  });

  it('exposes permissions from the auth service', () => {
    const { c } = create();
    expect(c.canRetry).toBe(true);
    expect(c.canToggle).toBe(true);
  });

  it('retry notifies with the translated result and blocks a second concurrent retry', () => {
    service.retry.mockReturnValue(of({ bookingId: 1, result: 'ODD', status: null, reconciliationStatus: null, notes: null }));
    const { c, info } = create();
    c.retryingId = 9;
    c.retry(1);
    expect(service.retry).not.toHaveBeenCalled();
    c.retryingId = null;
    c.retry(1);
    expect(info).toHaveBeenCalledWith('adminTrainRecon.toast.retried');
    expect(c.outcomeLabel('ODD')).toBe('ODD');
    expect(c.outcomeLabel('')).toBe('');
    expect(c.outcomeLabel('CONFIRMED')).toBe('adminTrainRecon.outcomes.CONFIRMED');
  });

  it('retry failure clears the busy flag and notifies', () => {
    service.retry.mockReturnValue(throwError(() => new Error('x')));
    const { c, notify } = create();
    c.retry(4);
    expect(c.retryingId).toBeNull();
    expect(notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainRecon.errors.retry');
  });

  it('only opens the toggle confirmation when a status is loaded and nothing is toggling', () => {
    service.status.mockReturnValue(throwError(() => new Error('x')));
    const { c } = create();
    c.toggleJob();
    expect(c.confirmingToggle).toBe(false);
    c.confirmToggle();
    expect(service.stop).not.toHaveBeenCalled();
    c.status = { running: true, enabled: true, paused: false, checkIntervalMs: 1000, batchSize: 1 };
    c.toggling = true;
    c.toggleJob();
    c.confirmToggle();
    expect(c.confirmingToggle).toBe(false);
    expect(service.stop).not.toHaveBeenCalled();
  });

  it('resumes a paused job and reloads the status', () => {
    service.status.mockReturnValue(of({ running: false, enabled: true, paused: true, checkIntervalMs: 1000, batchSize: 1 }));
    service.start.mockReturnValue(of({ message: 'ok', running: true }));
    const { c, success } = create();
    c.confirmToggle();
    expect(service.start).toHaveBeenCalledTimes(1);
    expect(success).toHaveBeenCalledWith('adminTrainRecon.toast.resumed');
    expect(service.status).toHaveBeenCalledTimes(2);
  });

  it('reports a failing pause and keeps the confirmation open', () => {
    service.stop.mockReturnValue(throwError(() => new Error('x')));
    const { c, notify } = create();
    c.toggleJob();
    c.confirmToggle();
    expect(c.toggling).toBe(false);
    expect(c.confirmingToggle).toBe(true);
    expect(notify).toHaveBeenCalledWith(expect.any(Error), 'adminTrainRecon.errors.toggle');
  });

  it('announces a pause with the paused message', () => {
    service.stop.mockReturnValue(of({ message: 'ok', running: false }));
    const { c, success } = create();
    c.confirmToggle();
    expect(success).toHaveBeenCalledWith('adminTrainRecon.toast.paused');
  });

  it('gives tones and labels with fallbacks', () => {
    const { c } = create();
    expect(c.reconLabel(null)).toBe('');
    expect(c.reconLabel('MYSTERY')).toBe('MYSTERY');
    expect(typeof c.reconTone('MANUAL_REVIEW')).toBe('string');
    expect(typeof c.irctcTone('X')).toBe('string');
    expect(typeof c.outcomeTone('CONFIRMED')).toBe('string');
    expect(c.money(null)).toBe('');
    expect(c.money(10)).toContain('10');
    expect(c.money({ code: 'INR', value: 10 })).toContain('10');
    expect(c.intervalLabelSeconds).toBe(30);
  });

  it('uses a minimum interval label when there is no status', () => {
    service.status.mockReturnValue(throwError(() => new Error('x')));
    expect(create().c.intervalLabelSeconds).toBe(1);
  });

  it('renders table cells with fallbacks', () => {
    const { c } = create();
    const render = (cols: { key: string; render?: (r: never) => string }[], key: string, row: object) => cols.find((x) => x.key === key)!.render!(row as never);
    const tz = TestBed.inject(RouTimezoneService);
    const fmt = vi.spyOn(tz, 'formatDateTime').mockImplementation((v: unknown) => `d:${v}`);

    expect(render(c.pendingColumns, 'pnr', { pnr: 'P1', bookingId: 7 })).toBe('P1 · 7');
    expect(render(c.pendingColumns, 'pnr', { pnr: null, bookingId: 7 })).toBe('adminShared.fields.none · 7');
    expect(render(c.pendingColumns, 'capturedAt', { capturedAt: '2026-01-01' })).toBe('d:2026-01-01');
    expect(render(c.pendingColumns, 'capturedAt', { capturedAt: null })).toBe('');
    expect(render(c.pendingColumns, 'amount', { amount: null })).toBe('');

    const q = { pnr: 'P', bookingId: 1, clientTxnId: 'c1', irctcStatus: 'S', reconciliationStatus: 'MANUAL_REVIEW', lastCheckedAt: 'a', nextCheckAt: 'b', notes: 'n', refundFlaggedAt: 'r' };
    expect(render(c.queueColumns, 'clientTxnId', q)).toBe('c1');
    expect(render(c.queueColumns, 'irctcStatus', q)).toBe('S');
    expect(render(c.queueColumns, 'reconciliationStatus', q)).not.toBe('');
    expect(render(c.queueColumns, 'lastCheckedAt', q)).toBe('d:a');
    expect(render(c.queueColumns, 'nextCheckAt', q)).toBe('d:b');
    expect(render(c.queueColumns, 'notes', q)).toBe('n');
    expect(render(c.queueColumns, 'refundFlaggedAt', q)).toBe('d:r');
    const blank = { pnr: null, bookingId: 1, clientTxnId: null, irctcStatus: null, reconciliationStatus: null, notes: null };
    expect(render(c.queueColumns, 'clientTxnId', blank)).toBe('');
    expect(render(c.queueColumns, 'irctcStatus', blank)).toBe('');
    expect(render(c.queueColumns, 'notes', blank)).toBe('');

    const u = { bookingId: 3, clientTxnId: 't', razorpayOrderId: 'o', amount: { code: 'INR', value: 5 }, createdAt: 'z' };
    expect(render(c.unverifiedColumns, 'bookingId', u)).toBe('3');
    expect(render(c.unverifiedColumns, 'clientTxnId', u)).toBe('t');
    expect(render(c.unverifiedColumns, 'razorpayOrderId', u)).toBe('o');
    expect(render(c.unverifiedColumns, 'amount', u)).toContain('5');
    expect(render(c.unverifiedColumns, 'createdAt', u)).toBe('d:z');
    expect(render(c.unverifiedColumns, 'clientTxnId', { clientTxnId: null })).toBe('');
    expect(render(c.unverifiedColumns, 'razorpayOrderId', { razorpayOrderId: null })).toBe('');

    fmt.mockReturnValue('');
    expect(render(c.pendingColumns, 'capturedAt', { capturedAt: 'raw' })).toBe('raw');
    fmt.mockImplementation(() => {
      throw new Error('bad date');
    });
    expect(render(c.pendingColumns, 'capturedAt', { capturedAt: 'raw2' })).toBe('raw2');
  });
});
