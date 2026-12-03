import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { partial, PrivilegeStub } from '../../../testing/component-test.helpers';
import { NotificationService } from '../../shared/services/notification-service';
import { PaymentService, PaymentTransaction } from '../../shared/services/payment.service';
import { DEFAULT_REFUND_REASON, DETAIL_SECTIONS } from './transaction-detail.constants';
import { TransactionDetail } from './transaction-detail';

const pay = (over: Partial<PaymentTransaction> = {}): PaymentTransaction =>
  partial<PaymentTransaction>({ id: 'i1', paymentId: 'p1', status: 'CAPTURED', customerName: 'Ann', paymentMode: 'razorpay', ...over });

describe('TransactionDetail', () => {
  const svc = { getTransaction: vi.fn(), getStateTransitions: vi.fn(), checkStatus: vi.fn(), refund: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const router = { navigate: vi.fn() };
  let id: string | null;
  let action: string | null;
  let access: PrivilegeStub;
  let fixture: ComponentFixture<TransactionDetail>;
  let c: TransactionDetail;

  beforeEach(async () => {
    id = 'p1';
    action = null;
    access = new PrivilegeStub(['ADMIN_PAYMENT_CHECK_STATUS', 'ADMIN_PAYMENT_REFUND']);
    [...Object.values(svc), notify.success, notify.error, router.navigate].forEach((m) => m.mockReset());
    svc.getTransaction.mockReturnValue(of(pay()));
    svc.getStateTransitions.mockReturnValue(of([{ source: 'CHECKOUT' }]));
    svc.checkStatus.mockReturnValue(of({}));
    svc.refund.mockReturnValue(of({}));
    await TestBed.configureTestingModule({
      declarations: [TransactionDetail],
      imports: [ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: PaymentService, useValue: svc },
        { provide: NotificationService, useValue: notify },
        { provide: Router, useValue: router },
        { provide: RouPrivilegeAccessService, useValue: access },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => id }, queryParamMap: { get: () => action } } } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(TransactionDetail);
    c = fixture.componentInstance;
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads the payment and its lifecycle', () => {
    fixture.detectChanges();
    expect(svc.getTransaction).toHaveBeenCalledWith('p1');
    expect(c.payment?.paymentId).toBe('p1');
    expect(c.transitions).toHaveLength(1);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.refunding).toBe(false);
    expect(c.status).toBe('CAPTURED');
    expect(c.canRefund).toBe(true);
    expect(c.canInquire).toBe(false);
    expect(c.visibleSections.length).toBeGreaterThan(0);
  });

  it('reports a missing id, an unknown payment and load failures', () => {
    id = null;
    fixture.detectChanges();
    expect(c.loadError).toBe('adminFinance.transactionDetail.notFound');
    expect(svc.getTransaction).not.toHaveBeenCalled();
    expect(c.loading).toBe(false);
    expect(c.visibleSections).toEqual([]);
    expect(c.status).toBe('');
    expect(c.canRefund).toBe(false);
    expect(c.canInquire).toBe(false);
    c.id = 'x';
    svc.getTransaction.mockReturnValue(of({}));
    c.load();
    expect(c.loadError).toBe('adminFinance.transactionDetail.notFound');
    svc.getTransaction.mockReturnValue(of(null));
    c.load();
    expect(c.loadError).toBe('adminFinance.transactionDetail.notFound');
    svc.getTransaction.mockReturnValue(throwError(() => ({ error: { detail: 'D' } })));
    c.load();
    expect(c.loadError).toBe('D');
    svc.getTransaction.mockReturnValue(throwError(() => ({ error: { message: 'M' } })));
    c.load();
    expect(c.loadError).toBe('M');
    svc.getTransaction.mockReturnValue(throwError(() => ({})));
    c.load();
    expect(c.loadError).toBe('adminFinance.transactionDetail.loadFailed');
  });

  it('opens the refund form straight away when asked and refundable', () => {
    action = 'refund';
    fixture.detectChanges();
    expect(c.refunding).toBe(true);
    expect(c.refundForm.value.reason).toBe(DEFAULT_REFUND_REASON);
  });

  it('does not open the refund form for a non refundable payment', () => {
    action = 'refund';
    svc.getTransaction.mockReturnValue(of(pay({ status: 'FAILED' })));
    fixture.detectChanges();
    expect(c.refunding).toBe(false);
  });

  it('clears the lifecycle when it cannot be loaded', () => {
    svc.getStateTransitions.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(c.transitions).toEqual([]);
  });

  it('inquires the gateway for a pending payment', () => {
    svc.getTransaction.mockReturnValue(of(pay({ status: 'initiated' })));
    fixture.detectChanges();
    expect(c.canInquire).toBe(true);
    c.inquire();
    expect(svc.checkStatus).toHaveBeenCalledWith('p1');
    expect(notify.success).toHaveBeenCalledWith('adminFinance.transactionDetail.inquiryOk');
    expect(svc.getTransaction).toHaveBeenCalledTimes(2);
    expect(c.inquiring).toBe(false);
    svc.checkStatus.mockReturnValue(throwError(() => ({ error: { message: 'm' } })));
    c.inquire();
    expect(notify.error).toHaveBeenLastCalledWith('m');
    svc.checkStatus.mockReturnValue(throwError(() => ({ error: { detail: 'd' } })));
    c.inquire();
    expect(notify.error).toHaveBeenLastCalledWith('d');
    svc.checkStatus.mockReturnValue(throwError(() => ({})));
    c.inquire();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.transactionDetail.inquiryFailed');
  });

  it('ignores inquire without a payment or while one is running', () => {
    c.inquire();
    expect(svc.checkStatus).not.toHaveBeenCalled();
    c.payment = pay();
    c.inquiring = true;
    c.inquire();
    expect(svc.checkStatus).not.toHaveBeenCalled();
  });

  it('submits a refund with optional amount and handles failures', () => {
    fixture.detectChanges();
    c.openRefund();
    expect(c.refunding).toBe(true);
    c.refundForm.patchValue({ reason: '' });
    c.submitRefund();
    expect(svc.refund).not.toHaveBeenCalled();
    expect(c.refundForm.touched).toBe(true);
    c.refundForm.patchValue({ reason: 'dup', amount: { code: 'INR', value: 25 } });
    c.submitRefund();
    expect(svc.refund).toHaveBeenCalledWith('p1', { code: 'INR', value: 25 }, 'dup');
    expect(notify.success).toHaveBeenCalledWith('adminFinance.payments.refundOk');
    expect(c.refunding).toBe(false);
    expect(c.submitting).toBe(false);
    c.openRefund();
    c.submitRefund();
    expect(svc.refund).toHaveBeenLastCalledWith('p1', undefined, DEFAULT_REFUND_REASON);
    svc.refund.mockReturnValue(throwError(() => ({ error: { detail: 'd' } })));
    c.submitRefund();
    expect(notify.error).toHaveBeenLastCalledWith('d');
    svc.refund.mockReturnValue(throwError(() => ({ error: { message: 'm' } })));
    c.submitRefund();
    expect(notify.error).toHaveBeenLastCalledWith('m');
    svc.refund.mockReturnValue(throwError(() => ({})));
    c.submitRefund();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.payments.refundFailed');
    c.closeRefund();
    expect(c.refunding).toBe(false);
    c.payment = null;
    svc.refund.mockClear();
    c.submitRefund();
    expect(svc.refund).not.toHaveBeenCalled();
  });

  it('navigates to the invoice and back to the payments tab', () => {
    c.openInvoice();
    expect(router.navigate).toHaveBeenLastCalledWith(['invoice'], expect.anything());
    c.back();
    expect(router.navigate).toHaveBeenLastCalledWith(['../..'], expect.objectContaining({ queryParams: { tab: 'payments' } }));
  });

  it('hides empty fields and sections, and reads field values', () => {
    c.payment = pay({ paymentId: 'p1', invoiceNumber: '', receiptNumber: undefined });
    const refs = DETAIL_SECTIONS[0];
    expect(c.fieldsOf(refs).map((f) => f.prop)).toEqual(['paymentId']);
    expect(c.valueOf(refs.fields[0])).toBe('p1');
    c.payment = partial<PaymentTransaction>({});
    expect(c.visibleSections).toEqual([]);
    c.payment = null;
    expect(c.valueOf(refs.fields[0])).toBeUndefined();
  });

  it('formats labels, classes and currency', () => {
    expect(c.formatCurrency({ code: 'INR', value: 12345 })).toBe('₹12,345.00');
    expect(c.formatCurrency({ code: 'USD', value: 5 })).toBe('$5.00');
    // A legacy bare number (rolling deploy) is shown in the app currency.
    expect(c.formatCurrency(12345)).toBe('₹12,345.00');
    expect(c.formatCurrency(null)).toBe('₹0.00');
    expect(c.statusLabel('refunded')).toBe('adminFinance.transactionDetail.status.refunded');
    expect(c.statusLabel('odd')).toBe('odd');
    expect(c.statusLabel(null)).toBe('—');
    expect(c.statusClass('PARTIALLY_REFUNDED')).toBe('badge-refunded');
    expect(c.statusClass('odd')).toBe('badge-default');
    expect(c.statusClass(undefined)).toBe('badge-default');
    expect(c.methodLabel('payu')).toBe('adminFinance.transactionDetail.methods.payu');
    expect(c.methodLabel('upi')).toBe('upi');
    expect(c.methodLabel('')).toBe('—');
    expect(c.methodLabel(5)).toBe('—');
    expect(c.transitionSourceLabel('reconcile')).toContain('reconcile');
    expect(c.transitionSourceLabel('other')).toBe('other');
    expect(c.transitionSourceLabel(null)).toBe('');
  });

  it('shows the inquiry and refund actions only with their privileges', () => {
    svc.getTransaction.mockReturnValue(of(pay({ status: 'INITIATED' })));
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const before = el.querySelectorAll('button').length;
    access.grant([]);
    redraw();
    expect(el.querySelectorAll('button').length).toBeLessThan(before);
    access.grant(['ADMIN_PAYMENT_CHECK_STATUS', 'ADMIN_PAYMENT_REFUND']);
    redraw();
    expect(el.querySelectorAll('button').length).toBe(before);
  });

  it('keeps the page in the loading state until data arrives', () => {
    svc.getTransaction.mockReturnValue(new Subject());
    fixture.detectChanges();
    expect(c.loading).toBe(true);
    expect(c.payment).toBeNull();
  });
});
