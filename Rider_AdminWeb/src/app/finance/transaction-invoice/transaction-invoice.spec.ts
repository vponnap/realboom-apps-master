import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { partial } from '../../../testing/component-test.helpers';
import { PaymentService, PaymentTransaction } from '../../shared/services/payment.service';
import { TransactionInvoice } from './transaction-invoice';

const pay = (over: Partial<PaymentTransaction> = {}): PaymentTransaction =>
  partial<PaymentTransaction>({ id: 'i1', paymentId: 'p1', status: 'SETTLED', ...over });

describe('TransactionInvoice', () => {
  const svc = { getTransaction: vi.fn(), getStateTransitions: vi.fn() };
  const router = { navigate: vi.fn() };
  let id: string | null;
  let fixture: ComponentFixture<TransactionInvoice>;
  let c: TransactionInvoice;

  beforeEach(async () => {
    id = 'p1';
    [...Object.values(svc), router.navigate].forEach((m) => m.mockReset());
    svc.getTransaction.mockReturnValue(of(pay()));
    svc.getStateTransitions.mockReturnValue(of([{ source: 'CHECKOUT' }]));
    await TestBed.configureTestingModule({
      declarations: [TransactionInvoice],
      imports: [TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: PaymentService, useValue: svc },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => id } } } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(TransactionInvoice);
    c = fixture.componentInstance;
  });

  afterEach(() => {
    vi.restoreAllMocks();
    document.body.classList.remove('printing-txn-invoice');
  });

  it('loads the payment and lifecycle and toggles the print body class', () => {
    fixture.detectChanges();
    expect(document.body.classList.contains('printing-txn-invoice')).toBe(true);
    expect(c.payment?.paymentId).toBe('p1');
    expect(c.transitions).toHaveLength(1);
    expect(c.loading).toBe(false);
    expect(c.isPaid).toBe(true);
    fixture.destroy();
    expect(document.body.classList.contains('printing-txn-invoice')).toBe(false);
  });

  it('reports a missing id, unknown payment and failures', () => {
    id = null;
    fixture.detectChanges();
    expect(c.loadError).toBe('adminFinance.transactionDetail.notFound');
    expect(c.loading).toBe(false);
    expect(c.isPaid).toBe(false);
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

  it('clears the lifecycle when it cannot be loaded', () => {
    svc.getStateTransitions.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(c.transitions).toEqual([]);
  });

  it('prints and navigates back', () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined);
    c.print();
    expect(print).toHaveBeenCalled();
    c.back();
    expect(router.navigate).toHaveBeenCalledWith(['..'], expect.anything());
  });

  it('says an unpaid payment is not paid', () => {
    svc.getTransaction.mockReturnValue(of(pay({ status: 'failed' })));
    fixture.detectChanges();
    expect(c.isPaid).toBe(false);
  });

  it('formats currency, status and method', () => {
    expect(c.formatCurrency({ code: 'INR', value: 1234.5 })).toBe('₹1,234.50');
    expect(c.formatCurrency(1234.5)).toBe('₹1,234.50');
    expect(c.formatCurrency(null)).toBe('₹0.00');
    expect(c.statusLabel('captured')).toBe('adminFinance.transactionDetail.status.captured');
    expect(c.statusLabel('odd')).toBe('odd');
    expect(c.statusLabel(null)).toBe('—');
    expect(c.statusClass('failed')).toBe('badge-failed');
    expect(c.statusClass('odd')).toBe('badge-default');
    expect(c.statusClass(null)).toBe('badge-default');
    expect(c.methodLabel('cash')).toBe('adminFinance.transactionDetail.methods.cash');
    expect(c.methodLabel('upi')).toBe('upi');
    expect(c.methodLabel(null)).toBe('—');
  });
});
