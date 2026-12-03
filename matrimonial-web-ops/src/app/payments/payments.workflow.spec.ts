import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { OpsPaymentTransaction, Refund } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { Payments } from './payments';
import { PAYMENTS_LOAD_ERROR_KEY, buildPaymentsColumns, codeLabel } from './payments.constants';

const PAYMENT = (id: string, extra: Partial<OpsPaymentTransaction> = {}) =>
  ({
    id,
    status: 'SUCCEEDED',
    type: 'SUBSCRIPTION',
    gatewayType: 'RAZORPAY',
    amount: { code: 'INR', value: 500 },
    customerName: 'Asha',
    profileId: 'p1',
    productName: 'Gold',
    refund: null,
    createdAt: '2026-01-05T15:20:00',
    ...extra,
  }) as OpsPaymentTransaction;
const NS = 'matrimonyOps.payments.';

describe('Payments workflows', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(): Payments {
    TestBed.configureTestingModule({
      declarations: [Payments],
      imports: [TranslateModule.forRoot(), FormsModule],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(Payments);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [PAYMENT('a'), PAYMENT('b')], last: false, totalElements: 45 })),
      post: vi.fn().mockReturnValue(of(PAYMENT('a', { status: 'FAILED' }))),
    };
    confirm = vi.fn().mockReturnValue(of('reason'));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the first page without filters', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/payments', { page: 0, size: 20 });
    expect(page.payments).toHaveLength(2);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(45);
  });

  it('sends the filters that are set, trimming the profile id', () => {
    const page = create();
    page.filterStatus = 'FAILED';
    page.filterType = 'CREDIT_PACK';
    page.filterGateway = 'PAYU';
    page.filterProfileId = '  p9 ';
    page.page = 3;
    page.applyFilters();
    expect(api.get).toHaveBeenLastCalledWith('/ops/payments', {
      page: 0,
      size: 20,
      status: 'FAILED',
      type: 'CREDIT_PACK',
      gatewayType: 'PAYU',
      profileId: 'p9',
    });
  });

  it('clears filters and reloads from the first page', () => {
    const page = create();
    page.filterStatus = 'FAILED';
    page.filterProfileId = 'p9';
    page.clearFilters();
    expect(page.filterStatus).toBe('');
    expect(page.filterProfileId).toBe('');
    expect(api.get).toHaveBeenLastCalledWith('/ops/payments', { page: 0, size: 20 });
  });

  it('pages and resizes', () => {
    const page = create();
    page.goToPage(2);
    expect(api.get).toHaveBeenLastCalledWith('/ops/payments', { page: 2, size: 20 });
    page.changeSize(100);
    expect(api.get).toHaveBeenLastCalledWith('/ops/payments', { page: 0, size: 100 });
  });

  it('shows a translated error when the load fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.errorKey).toBe(PAYMENTS_LOAD_ERROR_KEY);
    expect(page.loading).toBe(false);
  });

  it('expands one row at a time and finds the expanded payment', () => {
    const page = create();
    expect(page.expandedPayment).toBeNull();
    page.toggleExpanded(PAYMENT('a'));
    expect(page.expandedPayment?.id).toBe('a');
    page.toggleExpanded(PAYMENT('b'));
    expect(page.expandedPayment?.id).toBe('b');
    page.toggleExpanded(PAYMENT('b'));
    expect(page.expandedId).toBeNull();
  });

  it('recheck replaces the row with the gateway answer and toasts the new status', () => {
    const page = create();
    page.recheck(PAYMENT('a'));
    expect(page.payments[0].status).toBe('FAILED');
    expect(page.payments[1].id).toBe('b');
    expect(toast.success).toHaveBeenCalled();
    expect(page.busyId).toBeNull();
  });

  it('recheck failure toasts and clears the busy marker', () => {
    const page = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.recheck(PAYMENT('a'));
    expect(toast.error).toHaveBeenCalledWith(`${NS}recheckFailed`);
    expect(page.busyId).toBeNull();
  });

  it('override sends the status and reason, and updates the row', () => {
    const page = create();
    page.override(PAYMENT('a'), 'FAILED');
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ destructive: true, notesRequired: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/payments/a/status', { status: 'FAILED', reason: 'reason' });
    expect(page.payments[0].status).toBe('FAILED');
    expect(toast.success).toHaveBeenCalled();
  });

  it('override does nothing without a reason, and toasts when it fails', () => {
    const page = create();
    confirm.mockReturnValueOnce(of(null));
    page.override(PAYMENT('a'), 'FAILED');
    confirm.mockReturnValueOnce(of(''));
    page.override(PAYMENT('a'), 'FAILED');
    expect(api.post).not.toHaveBeenCalled();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.override(PAYMENT('a'), 'FAILED');
    expect(toast.error).toHaveBeenCalledWith(`${NS}override.failed`);
    expect(page.busyId).toBeNull();
  });

  it('refund via the gateway or manually uses the matching dialog text and reloads', () => {
    api.post.mockReturnValue(of({ entitlementOutcome: 'Credits withdrawn' }));
    const page = create();
    page.refund(PAYMENT('a'), 'GATEWAY');
    expect(confirm.mock.calls[0][0].title).toContain('titleGateway');
    expect(api.post).toHaveBeenCalledWith('/ops/payments/a/refund', { mode: 'GATEWAY', reason: 'reason' });
    expect(toast.success).toHaveBeenLastCalledWith('Credits withdrawn');
    page.refund(PAYMENT('a'), 'MANUAL');
    expect(confirm.mock.calls[1][0].title).toContain('titleManual');
    expect(api.get).toHaveBeenCalledTimes(3);
  });

  it('summarises a refund with its amount in the currency's decimals and the translated status', () => {
    const page = create();
    const refund = { amount: { code: 'INR', value: 250 }, status: 'SUCCEEDED' } as Refund;
    expect(page.refundSummaryParams(refund)).toEqual({ currency: 'INR', amount: '250.00', status: page.statusLabel('SUCCEEDED') });
  });

  it('refund shows a translated confirmation when the server gave no outcome', () => {
    api.post.mockReturnValue(of({}));
    const page = create();
    page.refund(PAYMENT('a'), 'MANUAL');
    expect(toast.success).toHaveBeenLastCalledWith(`${NS}refundDialog.recorded`);
  });

  it('refund does nothing without a reason, and surfaces the server message on refusal', () => {
    const page = create();
    confirm.mockReturnValueOnce(of(null));
    page.refund(PAYMENT('a'), 'MANUAL');
    expect(api.post).not.toHaveBeenCalled();
    api.post.mockReturnValueOnce(throwError(() => ({ error: { message: 'No gateway refund integration' } })));
    page.refund(PAYMENT('a'), 'GATEWAY');
    expect(toast.error).toHaveBeenLastCalledWith('No gateway refund integration');
    api.post.mockReturnValueOnce(throwError(() => ({})));
    page.refund(PAYMENT('a'), 'GATEWAY');
    expect(toast.error).toHaveBeenLastCalledWith(`${NS}refundDialog.failed`);
    expect(page.busyId).toBeNull();
  });

  it('offers a refund only for a succeeded payment without one', () => {
    const page = create();
    expect(page.canRefund(PAYMENT('a'))).toBe(true);
    expect(page.canRefund(PAYMENT('a', { status: 'FAILED' }))).toBe(false);
    expect(page.canRefund(PAYMENT('a', { refund: {} as never }))).toBe(false);
  });

  it('labels statuses and gateways, falling back to raw codes', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { payments: { statuses: { FAILED: 'Failed' } } } });
    expect(page.statusLabel('FAILED')).toBe('Failed');
    expect(page.statusLabel('NEW')).toBe('NEW');
    expect(page.gatewayLabel('PAYU')).toBe('PAYU');
  });

  it('rebuilds columns on a language change', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { payments: { columns: { customer: 'Customer' } } } });
    expect(page.columns[0].label).toBe('Customer');
  });
});

describe('payment columns', () => {
  const translate = { instant: (k: string) => k } as unknown as TranslateService;
  const columns = buildPaymentsColumns(translate);

  it('shows customer and profile, with a placeholder for deleted profiles', () => {
    expect(columns[0].render!(PAYMENT('a'))).toBe('Asha · p1');
    expect(columns[0].render!(PAYMENT('a', { customerName: null as never }))).toBe(`${NS}deletedProfile · p1`);
  });

  it('shows product, or the type label when there is no product', () => {
    expect(columns[1].render!(PAYMENT('a'))).toBe('Gold');
    expect(columns[1].render!(PAYMENT('a', { productName: null as never }))).toBe('SUBSCRIPTION');
  });

  it('shows amount, status with refund marker, gateway and start time', () => {
    expect(columns[2].render!(PAYMENT('a'))).toBe('₹500.00');
    expect(columns[2].render!(PAYMENT('a', { amount: null }))).toBe('—');
    expect(columns[3].render!(PAYMENT('a'))).toBe('SUCCEEDED');
    expect(columns[3].render!(PAYMENT('a', { refund: {} as never }))).toBe(`SUCCEEDED · ${NS}refundedMarker`);
    expect(columns[4].render!(PAYMENT('a'))).toBe('RAZORPAY');
    expect(columns[5].render!(PAYMENT('a'))).toBe('5 Jan 2026, 15:20');
  });

  it('codeLabel returns the translation when the bundle has one', () => {
    const t = { instant: (k: string) => (k === `${NS}statuses.OK` ? 'Fine' : k) } as unknown as TranslateService;
    expect(codeLabel(t, 'statuses', 'OK')).toBe('Fine');
    expect(codeLabel(t, 'statuses', 'NO')).toBe('NO');
  });
});
