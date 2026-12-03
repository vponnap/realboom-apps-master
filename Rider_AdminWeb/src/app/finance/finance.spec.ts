import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { partial, PrivilegeStub } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { PaymentService, PaymentTransaction } from '../shared/services/payment.service';
import { DisputeRecord, EarningRecord, Finance, FinanceOverview, InvoiceRecord, PayoutBatch } from './finance';

const tx = (over: Partial<PaymentTransaction> = {}): PaymentTransaction => partial<PaymentTransaction>({ id: 'id1', paymentId: 'pay1', status: 'CAPTURED', ...over });

const overview = (over: Partial<FinanceOverview['summary']> = {}): FinanceOverview => ({
  summary: {
    month: '2026-01', gross_revenue: { code: 'INR', value: 200000 }, platform_commission: { code: 'INR', value: 20000 }, pending_payouts: { code: 'INR', value: 5000 }, pending_beneficiaries: 1,
    gst_payable: { code: 'INR', value: 900 }, net_payout: { code: 'INR', value: 1 }, open_disputes: 0, invoice_count: 2, source: 'earnings', ...over,
  },
  weekly_trend: [{ week: 'w1', gross: { code: 'INR', value: 1000 }, net: { code: 'INR', value: 800 } }, { week: 'w2', gross: { code: 'INR', value: 0 }, net: { code: 'INR', value: 0 } }],
});

describe('Finance screen logic', () => {
  const api = { get: vi.fn(), post: vi.fn(), getBlob: vi.fn() };
  const pay = { getDashboardSummary: vi.fn(), getTransactions: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const router = { navigate: vi.fn() };
  const tz = { formatLocale: vi.fn((d: string) => `F:${d}`) };
  let tab: string | null;
  let c: Finance;
  let fixture: ComponentFixture<Finance>;
  let click: ReturnType<typeof vi.spyOn>;
  let urlBackup: { c: unknown; r: unknown };

  beforeEach(async () => {
    tab = null;
    [api.get, api.post, api.getBlob, pay.getDashboardSummary, pay.getTransactions, notify.success, notify.error, router.navigate].forEach((m) => m.mockReset());
    api.get.mockImplementation(() => of({}));
    api.post.mockReturnValue(of({}));
    pay.getDashboardSummary.mockReturnValue(of(null));
    pay.getTransactions.mockReturnValue(of({ content: [], totalElements: 0 }));
    await TestBed.configureTestingModule({
      declarations: [Finance],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: PaymentService, useValue: pay },
        { provide: NotificationService, useValue: notify },
        { provide: Router, useValue: router },
        { provide: RouTimezoneService, useValue: tz },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => tab } } } },
      ],
    }).overrideComponent(Finance, { set: { template: '', templateUrl: undefined, styleUrl: undefined } }).compileComponents();
    fixture = TestBed.createComponent(Finance);
    c = fixture.componentInstance;
    urlBackup = { c: window.URL.createObjectURL, r: window.URL.revokeObjectURL };
    window.URL.createObjectURL = vi.fn(() => 'blob:x');
    window.URL.revokeObjectURL = vi.fn();
    click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
  });

  afterEach(() => {
    window.URL.createObjectURL = urlBackup.c as typeof URL.createObjectURL;
    window.URL.revokeObjectURL = urlBackup.r as typeof URL.revokeObjectURL;
    click.mockRestore();
    vi.restoreAllMocks();
  });

  it('starts on the overview and loads it', () => {
    api.get.mockReturnValue(of(overview()));
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/finance/overview', { month: c.selectedOverviewMonth });
    expect(c.overviewSummary?.gross_revenue).toEqual({ code: 'INR', value: 200000 });
    expect(c.overviewStatCards).toHaveLength(4);
    expect(c.overviewStatCards[0].label).toContain('overview.cards.fromEarnings');
    expect(c.overviewStatCards[0].value).toBe('₹2.00L');
    expect(c.lastUpdated).not.toBeNull();
    expect(c.overviewLoading).toBe(false);
    expect(c.maxWeeklyAmount).toBe(1000);
    expect(c.chartAxisLabels).toEqual(['₹0.00', '₹500.00', '₹1.0K']);
    expect(c.weeklyBarHeight({ code: 'INR', value: 500 })).toBe(80);
    expect(c.weeklyBarHeight(null)).toBe(0);
    expect(c.pendingPayoutsAmount).toBe('₹5.0K');
    expect(c.pendingBeneficiariesLabel).toContain('beneficiaryOne');
  });

  it('opens the tab requested in the query and ignores unknown ones', () => {
    tab = 'gst';
    c.ngOnInit();
    expect(c.activeTab).toBe('gst');
    expect(api.get).toHaveBeenCalledWith('/admin/gst-report', { month: c.selectedMonth });
    api.get.mockClear();
    tab = 'bogus';
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/finance/overview', expect.anything());
  });

  it('dispatches every tab to its loader', () => {
    c.ngOnInit();
    api.get.mockClear();
    const urls = () => api.get.mock.calls.map((x) => x[0]);
    c.setTab('overview');
    c.setTab('gst');
    c.setTab('payouts');
    c.setTab('invoices');
    c.setTab('disputes');
    expect(urls()).toEqual(['/admin/finance/overview', '/admin/gst-report', '/admin/payouts', '/admin/invoices', '/admin/disputes']);
    c.setTab('payments');
    expect(pay.getDashboardSummary).toHaveBeenCalled();
    expect(pay.getTransactions).toHaveBeenCalled();
    api.get.mockClear();
    c.setTab('earnings');
    c.setTab('audit');
    expect(api.get).not.toHaveBeenCalled();
    expect(c.activeTab).toBe('audit');
  });

  it('handles overview failures, empty payloads and month changes', () => {
    c.ngOnInit();
    api.get.mockReturnValue(of({}));
    c.onOverviewMonthChange('2026-02');
    expect(c.selectedOverviewMonth).toBe('2026-02');
    expect(c.overviewSummary).toBeNull();
    expect(c.weeklyData).toEqual([]);
    expect(c.overviewStatCards).toEqual([]);
    expect(c.pendingPayoutsAmount).toBe('—');
    expect(c.maxWeeklyAmount).toBe(1);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadOverview();
    expect(c.overviewError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('adminFinance.overview.loadFailed');
  });

  it('builds overview cards for rides source, zero revenue and several beneficiaries', () => {
    api.get.mockReturnValue(of(overview({ source: 'rides', gross_revenue: null, pending_beneficiaries: 3 })));
    c.ngOnInit();
    expect(c.overviewStatCards[0].label).toContain('overview.cards.fromRides');
    expect(c.overviewStatCards[1].label).toContain('overview.cards.commissionPct');
    expect(c.pendingBeneficiariesLabel).toContain('beneficiaryOther');
    c.overviewSummary = null;
    expect(c.pendingBeneficiariesLabel).toContain('beneficiaryOther');
  });

  it('loads the GST report, exposes metrics and exports it as csv', () => {
    c.ngOnInit();
    c.exportGstr1();
    expect(notify.error).toHaveBeenCalledWith('adminFinance.gst.noData');
    expect(click).not.toHaveBeenCalled();
    expect(c.gstMetrics).toEqual([]);
    api.get.mockReturnValue(of({ total_taxable_turnover: { code: 'INR', value: 1 }, output_gst_18pct: { code: 'INR', value: 2 }, input_tax_credit: { code: 'INR', value: 3 }, net_gst_payable: { code: 'INR', value: 12000000 }, gstin: 'G1', export_ready: true }));
    c.onMonthChange('2026-03');
    expect(c.selectedMonth).toBe('2026-03');
    expect(api.get).toHaveBeenLastCalledWith('/admin/gst-report', { month: '2026-03' });
    const metrics = c.gstMetrics;
    expect(metrics).toHaveLength(6);
    expect(metrics[3]).toEqual({ label: 'adminFinance.gst.netPayable', value: '₹1.20Cr', highlight: true });
    expect(metrics[5].value).toBe('adminFinance.common.yes');
    c.exportGstr1();
    expect(click).toHaveBeenCalledTimes(1);
    expect(window.URL.revokeObjectURL).toHaveBeenCalledWith('blob:x');
    c.gstReport!.export_ready = false;
    expect(c.gstMetrics[5].value).toBe('adminFinance.common.no');
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadGstReport();
    expect(c.gstError).toBe(true);
    expect(c.gstReport).toBeNull();
    expect(c.gstLoading).toBe(false);
  });

  it('initiates payouts with validation, success and error', () => {
    c.ngOnInit();
    c.payoutForm.patchValue({ period_from: '' });
    c.initiatePayouts();
    expect(notify.error).toHaveBeenCalledWith('adminFinance.payouts.fillAll');
    expect(api.post).not.toHaveBeenCalled();
    c.payoutForm.patchValue({ period_from: '2026-01-01', period_to: '2026-01-31' });
    c.initiatePayouts();
    expect(api.post).toHaveBeenCalledWith('/admin/payouts/initiate', {
      payoutType: 'driver', beneficiaryIds: [], periodFrom: '2026-01-01', periodTo: '2026-01-31', mode: 'razorpay_payout',
    });
    expect(notify.success).toHaveBeenCalledWith('adminFinance.payouts.success');
    expect(api.get).toHaveBeenCalledWith('/admin/payouts', { page: 0, size: 20 });
    expect(c.payoutLoading).toBe(false);
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'denied' } })));
    c.initiatePayouts();
    expect(notify.error).toHaveBeenLastCalledWith('denied');
    api.post.mockReturnValue(throwError(() => ({})));
    c.initiatePayouts();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.payouts.failed');
    expect(c.payoutLoading).toBe(false);
  });

  it('loads payouts, shows and dismisses a batch', () => {
    c.ngOnInit();
    api.get.mockReturnValue(of({ content: [{ id: 'p1' }] }));
    c.loadPayouts();
    expect(c.payouts).toEqual([{ id: 'p1' }]);
    api.get.mockReturnValue(of({}));
    c.loadPayouts();
    expect(c.payouts).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.payouts = [{ id: 'z' }];
    c.loadPayouts();
    expect(c.payouts).toEqual([]);
    api.get.mockReturnValue(of({ id: 'p9' }));
    c.viewPayout('p9');
    expect(api.get).toHaveBeenLastCalledWith('/admin/payouts/p9');
    expect(c.payoutDetail).toEqual({ id: 'p9' });
    c.dismissPayoutDetail();
    expect(c.payoutDetail).toBeNull();
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'nope' } })));
    c.viewPayout('p9');
    expect(notify.error).toHaveBeenLastCalledWith('nope');
    api.get.mockReturnValue(throwError(() => ({})));
    c.viewPayout('p9');
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.payouts.loadFailed');
  });

  it('labels the payout period', () => {
    c.ngOnInit();
    c.payoutForm.patchValue({ period_from: '2026-01-01', period_to: '2026-01-31' });
    expect(c.payoutPeriodLabel).toBe('F:2026-01-01 – F:2026-01-31');
    c.payoutForm.patchValue({ period_to: '' });
    expect(c.payoutPeriodLabel).toBe('—');
    (c as unknown as { payoutForm: unknown }).payoutForm = undefined;
    expect(c.payoutPeriodLabel).toBe('—');
  });

  it('generates an invoice, downloads its pdf and handles every failure', () => {
    c.ngOnInit();
    c.generateInvoice();
    expect(notify.error).toHaveBeenCalledWith('adminFinance.invoices.fillAll');
    c.invoiceForm.patchValue({ entity_id: 'd1', week_start_date: '2026-01-05' });
    const open = vi.spyOn(window, 'open').mockImplementation(() => null);
    api.post.mockReturnValue(of({ invoice_id: 'inv1' }));
    api.getBlob.mockReturnValue(of(new Blob(['x'])));
    c.generateInvoice();
    expect(api.post).toHaveBeenCalledWith('/admin/invoices/generate', { entityType: 'driver', entityId: 'd1', weekStartDate: '2026-01-05' });
    expect(api.getBlob).toHaveBeenCalledWith('/admin/invoices/inv1/pdf');
    expect(open).toHaveBeenCalledWith('blob:x', '_blank');
    expect(notify.success).toHaveBeenCalledWith('adminFinance.invoices.success');
    expect(c.invoiceLoading).toBe(false);

    api.getBlob.mockReturnValue(throwError(() => new Error('x')));
    c.generateInvoice();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.invoices.pdfFailed');
    expect(c.invoiceLoading).toBe(false);

    api.post.mockReturnValue(of({}));
    c.generateInvoice();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.invoices.noId');

    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'D' } })));
    c.generateInvoice();
    expect(notify.error).toHaveBeenLastCalledWith('D');
    api.post.mockReturnValue(throwError(() => ({ message: 'M' })));
    c.generateInvoice();
    expect(notify.error).toHaveBeenLastCalledWith('M');
    api.post.mockReturnValue(throwError(() => ({})));
    c.generateInvoice();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.invoices.generationFailed');

    api.getBlob.mockReturnValue(of(new Blob(['x'])));
    c.downloadInvoicePdf('i7');
    expect(click).toHaveBeenCalled();
    api.getBlob.mockReturnValue(throwError(() => new Error('x')));
    c.downloadInvoicePdf('i7');
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.invoices.downloadFailed');
  });

  it('loads and views invoices', () => {
    c.ngOnInit();
    api.get.mockReturnValue(of({ content: [{ id: 'i1' }] }));
    c.loadInvoices();
    expect(c.invoices).toHaveLength(1);
    api.get.mockReturnValue(of({}));
    c.loadInvoices();
    expect(c.invoices).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadInvoices();
    expect(c.invoices).toEqual([]);
    api.get.mockReturnValue(of({ id: 'i2' }));
    c.viewInvoice('i2');
    expect(c.invoiceDetail).toEqual({ id: 'i2' });
    c.dismissInvoiceDetail();
    expect(c.invoiceDetail).toBeNull();
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.viewInvoice('i2');
    expect(notify.error).toHaveBeenLastCalledWith('bad');
    api.get.mockReturnValue(throwError(() => ({})));
    c.viewInvoice('i2');
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.invoices.loadFailed');
  });

  it('loads earnings with totals and stat cards', () => {
    c.ngOnInit();
    c.earningsForm.patchValue({ entity_id: '' });
    c.loadEarnings();
    expect(api.get).not.toHaveBeenCalledWith(expect.stringContaining('/admin/earnings'));
    c.earningsForm.patchValue({ entity_id: 'd5' });
    api.get.mockReturnValue(of([
      { grossEarning: { code: 'INR', value: 100 }, commission: { code: 'INR', value: 10 }, netEarning: { code: 'INR', value: 90 } },
      // A legacy bare-number row (rolling deploy) still adds up.
      { grossAmount: 50, platformFee: 5, netAmount: 45 } as unknown as EarningRecord,
      {},
    ]));
    c.loadEarnings();
    expect(api.get).toHaveBeenLastCalledWith('/admin/earnings/driver/d5');
    expect(c.earningsTotals).toEqual({ gross: 150, commission: 15, net: 135 });
    expect(c.earningsCurrency).toBe('INR');
    expect(c.earningsStatCards.map((s) => s.value)).toEqual(['₹150.00', '₹15.00', '₹135.00']);
    expect(c.earningsLoading).toBe(false);
    api.get.mockReturnValue(of(null));
    c.loadEarnings();
    expect(c.earnings).toEqual([]);
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'E' } })));
    c.loadEarnings();
    expect(notify.error).toHaveBeenLastCalledWith('E');
    api.get.mockReturnValue(throwError(() => ({})));
    c.loadEarnings();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.earnings.loadFailed');
  });

  it('loads disputes and resolves them', () => {
    c.ngOnInit();
    const open: DisputeRecord = { id: 'd1', status: 'open' };
    api.get.mockReturnValue(of({ content: [open] }));
    c.loadDisputes();
    expect(c.disputes).toEqual([open]);
    api.get.mockReturnValue(of({}));
    c.loadDisputes();
    expect(c.disputes).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadDisputes();
    expect(c.disputesError).toBe(true);
    expect(c.disputesLoading).toBe(false);

    expect(c.canResolveDispute(open)).toBe(true);
    expect(c.canResolveDispute({ id: 'x' })).toBe(false);
    expect(c.canResolveDispute({ id: 'x', status: 'resolved' })).toBe(false);
    c.startResolve(open);
    expect(c.isResolving(open)).toBe(true);
    expect(c.isResolving({ id: 'other' })).toBe(false);
    c.submitResolve(open);
    expect(api.post).not.toHaveBeenCalled();
    c.resolveForm.patchValue({ notes: 'settled offline' });
    api.get.mockReturnValue(of({ content: [] }));
    c.submitResolve(open);
    expect(api.post).toHaveBeenCalledWith('/admin/disputes/d1/resolve', { notes: 'settled offline' });
    expect(notify.success).toHaveBeenCalledWith('adminFinance.disputes.resolved');
    expect(c.resolvingDispute).toBeNull();
    c.startResolve(open);
    c.resolveForm.patchValue({ notes: 'settled offline' });
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'R' } })));
    c.submitResolve(open);
    expect(notify.error).toHaveBeenLastCalledWith('R');
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitResolve(open);
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.disputes.resolveFailed');
    c.cancelResolve();
    expect(c.resolvingDispute).toBeNull();
  });

  it('exports the central audit trail as CSV and reports failure', () => {
    c.ngOnInit();
    const append = vi.spyOn(document.body, 'appendChild');
    api.getBlob.mockReturnValue(of(new Blob(['x'])));
    c.exportAudit();
    expect(api.getBlob).toHaveBeenLastCalledWith('/audit/events/export', {});
    expect((append.mock.calls[0][0] as HTMLAnchorElement).download).toBe('audit_export.csv');
    expect(notify.success).toHaveBeenCalledWith('adminFinance.audit.downloaded');
    c.auditForm.patchValue({ from_date: '2026-01-01', to_date: '2026-01-02', export_format: 'excel' });
    c.exportAudit();
    expect(api.getBlob).toHaveBeenLastCalledWith('/audit/events/export', { from: '2026-01-01T00:00:00Z', to: '2026-01-02T23:59:59.999Z' });
    expect((append.mock.calls[1][0] as HTMLAnchorElement).download).toBe('audit_export.csv');
    api.getBlob.mockReturnValue(throwError(() => new Error('x')));
    c.exportAudit();
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.audit.failed');
    expect(c.auditLoading).toBe(false);
  });

  it('loads the payment summary and transactions with paging and filter', () => {
    c.ngOnInit();
    const summary = { totalTransactions: 12, successCount: 9, successAmount: { code: 'INR', value: 150000 }, refundedAmount: { code: 'INR', value: 2000 }, failedCount: 3, successRate: 0.75 };
    pay.getDashboardSummary.mockReturnValue(of(summary));
    c.loadPaymentSummary();
    expect(c.paymentSummary).toBe(summary);
    expect(c.paymentSuccessRate).toBe('75.0%');
    const cards = c.paymentStatCards;
    expect(cards).toHaveLength(4);
    expect(cards[0].value).toBe('12');
    expect(cards[1].value).toBe('₹1.50L');
    expect(cards[3].value).toBe('75.0%');
    pay.getDashboardSummary.mockReturnValue(throwError(() => new Error('x')));
    c.loadPaymentSummary();
    expect(c.paymentSummary).toBeNull();
    expect(c.paymentSuccessRate).toBe('0%');
    expect(c.paymentStatCards).toEqual([]);

    pay.getTransactions.mockReturnValue(of({ content: [tx()], totalElements: 45 }));
    c.loadPayments();
    expect(c.payments).toHaveLength(1);
    expect(c.paymentsTotalElements).toBe(45);
    expect(c.paymentsTotalPages).toBe(3);
    pay.getTransactions.mockReturnValue(of(null));
    c.loadPayments();
    expect(c.payments).toEqual([]);
    expect(c.paymentsTotalElements).toBe(0);
    expect(c.paymentsTotalPages).toBe(1);

    pay.getTransactions.mockClear();
    c.paymentsGoToPage(0);
    expect(pay.getTransactions).not.toHaveBeenCalled();
    c.paymentsGoToPage(2);
    expect(pay.getTransactions).toHaveBeenLastCalledWith({ page: 2, size: 20, status: undefined });
    c.onPaymentStatusFilter('FAILED');
    expect(pay.getTransactions).toHaveBeenLastCalledWith({ page: 0, size: 20, status: 'FAILED' });
    c.paymentsPage = 3;
    c.paymentsOnPageSizeChange(50);
    expect(pay.getTransactions).toHaveBeenLastCalledWith({ page: 0, size: 50, status: 'FAILED' });
    pay.getTransactions.mockReturnValue(throwError(() => new Error('x')));
    c.loadPayments();
    expect(c.paymentsError).toBe(true);
    expect(notify.error).toHaveBeenLastCalledWith('adminFinance.payments.loadFailed');
    expect(c.paymentsLoading).toBe(false);
  });

  it('classifies and labels payment statuses and refundability', () => {
    expect(c.paymentStatusClass('captured')).toBe('badge-success');
    expect(c.paymentStatusClass('FAILED')).toBe('badge-failed');
    expect(c.paymentStatusClass('weird')).toBe('badge-default');
    expect(c.paymentStatusClass(null)).toBe('badge-default');
    expect(c.paymentStatusLabel('settled')).toBe('adminFinance.transactionDetail.status.settled');
    expect(c.paymentStatusLabel('weird')).toBe('weird');
    expect(c.paymentStatusLabel(undefined)).toBe('—');
    expect(c.canRefundPayment(tx({ status: 'settled' }))).toBe(true);
    expect(c.canRefundPayment(tx({ status: 'FAILED' }))).toBe(false);
    expect(c.canRefundPayment(tx({ status: undefined as unknown as string }))).toBe(false);
  });

  it('opens a transaction, optionally straight into the refund form', () => {
    c.openTransaction(tx());
    expect(router.navigate).toHaveBeenLastCalledWith(['transactions', 'pay1'], expect.objectContaining({ queryParams: undefined }));
    c.openTransaction(tx({ paymentId: '' }), 'refund');
    expect(router.navigate).toHaveBeenLastCalledWith(['transactions', 'id1'], expect.objectContaining({ queryParams: { action: 'refund' } }));
  });

  it('formats currency, dates, enums and status classes', () => {
    expect(c.formatCurrency({ code: 'INR', value: 1234567 })).toBe('₹1,234,567.00');
    expect(c.formatCurrency({ code: 'USD', value: 12.5 })).toBe('$12.50');
    expect(c.formatCurrency(1234567)).toBe('₹1,234,567.00');
    expect(c.formatCurrency(null)).toBe('₹0.00');
    expect(c.formatCompactCurrency({ code: 'INR', value: -20000000 })).toBe('₹-2.00Cr');
    expect(c.formatCompactCurrency({ code: 'INR', value: 250000 })).toBe('₹2.50L');
    expect(c.formatCompactCurrency({ code: 'USD', value: 2500 })).toBe('$2.5K');
    expect(c.formatCompactCurrency(2500)).toBe('₹2.5K');
    expect(c.formatCompactCurrency(25)).toBe('₹25.00');
    expect(c.formatCompactCurrency(NaN)).toBe('₹0.00');
    expect(c.formatDate('2026-01-01')).toBe('F:2026-01-01');
    expect(c.formatDate(null)).toBe('—');
    tz.formatLocale.mockReturnValueOnce('');
    expect(c.formatDate('raw')).toBe('raw');
    tz.formatLocale.mockImplementationOnce(() => { throw new Error('bad'); });
    expect(c.formatDate('boom')).toBe('boom');
    expect(c.enumLabel(null)).toBe('—');
    expect(c.enumLabel('zzz')).toBe('zzz');
    expect(c.statusLabel('')).toBe('—');
    const cases: [string, string][] = [
      ['open', 'badge-open'], ['Resolved', 'badge-success'], ['settled', 'badge-success'], ['success', 'badge-success'],
      ['processed', 'badge-success'], ['pending', 'badge-pending'], ['initiated', 'badge-pending'], ['failed', 'badge-failed'],
      ['rejected', 'badge-failed'], ['other', 'badge-default'], ['', 'badge-default'],
    ];
    for (const [input, out] of cases) expect(c.statusClass(input)).toBe(out);
    expect(c.statusClass(undefined as unknown as string)).toBe('badge-default');
  });

  it('renders each table cell for full and sparse rows', () => {
    c.ngOnInit();
    const cell = <T>(cols: { key: string; render?: (r: T) => string }[], key: string, row: T) => cols.find((x) => x.key === key)!.render!(row);

    const payout = partial<PayoutBatch>({ id: 'p1', batchReference: 'B1', payoutType: 'driver', status: 'pending', periodFrom: '2026-01-01', periodTo: '2026-01-31', totalAmount: { code: 'INR', value: 1500 } });
    const emptyPayout: PayoutBatch = { id: 'p2' };
    expect(cell(c.payoutColumns, 'batchReference', payout)).toBe('B1');
    expect(cell(c.payoutColumns, 'batchReference', emptyPayout)).toBe('p2');
    expect(cell(c.payoutColumns, 'payoutType', payout)).toContain('driver');
    expect(cell(c.payoutColumns, 'status', payout)).toBeTruthy();
    expect(cell(c.payoutColumns, 'periodFrom', payout)).toBe('F:2026-01-01 – F:2026-01-31');
    expect(cell(c.payoutColumns, 'periodFrom', { id: 'x', periodFrom: '2026-01-01' })).toBe('F:2026-01-01');
    expect(cell(c.payoutColumns, 'periodFrom', emptyPayout)).toBe('—');
    expect(cell(c.payoutColumns, 'totalAmount', payout)).toBe('₹1,500.00');
    expect(cell(c.payoutColumns, 'totalAmount', emptyPayout)).toBe('₹0.00');

    const inv = partial<InvoiceRecord>({ id: 'i1', invoiceNumber: 'N1', entityType: 'driver', entityId: 'd1', weekStartDate: '2026-01-05', status: 'open', totalAmount: { code: 'INR', value: 10 } });
    expect(cell(c.invoiceColumns, 'invoiceNumber', inv)).toBe('N1');
    expect(cell(c.invoiceColumns, 'invoiceNumber', { id: 'i2' })).toBe('i2');
    expect(cell(c.invoiceColumns, 'entityId', inv)).toContain(' · d1');
    expect(cell(c.invoiceColumns, 'weekStartDate', inv)).toBe('F:2026-01-05');
    expect(cell(c.invoiceColumns, 'weekStartDate', { id: 'i', weekStart: '2026-02-02' })).toBe('F:2026-02-02');
    expect(cell(c.invoiceColumns, 'status', inv)).toBeTruthy();
    expect(cell(c.invoiceColumns, 'totalAmount', inv)).toBe('₹10.00');
    expect(cell(c.invoiceColumns, 'totalAmount', { id: 'i' })).toBe('₹0.00');

    const earn: EarningRecord = { rideId: 'r1', weekStart: '2026-01-05', grossEarning: { code: 'INR', value: 100 }, commission: { code: 'INR', value: 10 }, netEarning: { code: 'INR', value: 90 }, status: 'settled' };
    expect(cell(c.earningColumns, 'rideId', earn)).toBe('r1');
    expect(cell(c.earningColumns, 'rideId', { referenceId: 'ref' })).toBe('ref');
    expect(cell(c.earningColumns, 'rideId', { id: 'eid' })).toBe('eid');
    expect(cell(c.earningColumns, 'rideId', {})).toBe('—');
    expect(cell(c.earningColumns, 'weekStart', earn)).toBe('F:2026-01-05');
    expect(cell(c.earningColumns, 'weekStart', { earnedAt: 'e' })).toBe('F:e');
    expect(cell(c.earningColumns, 'weekStart', { date: 'd' })).toBe('F:d');
    expect(cell(c.earningColumns, 'weekStart', { createdAt: 'c' })).toBe('F:c');
    expect(cell(c.earningColumns, 'grossEarning', earn)).toBe('₹100.00');
    expect(cell(c.earningColumns, 'grossEarning', { grossAmount: { code: 'INR', value: 7 } })).toBe('₹7.00');
    expect(cell(c.earningColumns, 'commission', { platformFee: { code: 'INR', value: 3 } })).toBe('₹3.00');
    expect(cell(c.earningColumns, 'netEarning', { netAmount: { code: 'INR', value: 4 } })).toBe('₹4.00');
    expect(cell(c.earningColumns, 'netEarning', {})).toBe('₹0.00');
    expect(cell(c.earningColumns, 'status', earn)).toBeTruthy();

    const disp: DisputeRecord = { id: 'd1', beneficiaryType: 'driver', beneficiaryId: 'b1', rideId: 'r1', status: 'open', claimedAmount: { code: 'INR', value: 50 }, reason: 'late', raisedAt: '2026-01-02' };
    expect(cell(c.disputeColumns, 'beneficiaryId', disp)).toContain(' · b1');
    expect(cell(c.disputeColumns, 'rideId', disp)).toBe('r1');
    expect(cell(c.disputeColumns, 'rideId', { id: 'x' })).toBe('—');
    expect(cell(c.disputeColumns, 'status', disp)).toBeTruthy();
    expect(cell(c.disputeColumns, 'claimedAmount', disp)).toBe('₹50.00');
    expect(cell(c.disputeColumns, 'claimedAmount', { id: 'x' })).toBe('₹0.00');
    expect(cell(c.disputeColumns, 'reason', disp)).toBe('late');
    expect(cell(c.disputeColumns, 'reason', { id: 'x' })).toBe('—');
    expect(cell(c.disputeColumns, 'raisedAt', disp)).toBe('F:2026-01-02');
    expect(cell(c.disputeColumns, 'raisedAt', { id: 'x', createdAt: 'cc' })).toBe('F:cc');

    const t1 = tx({ invoiceNumber: 'INV', transactionId: 'T1', customerName: 'Ann', mobile: '99', transactionAmount: { code: 'INR', value: 500 }, paymentMode: 'UPI', refundStatus: 'refunded', createdAt: '2026-01-03' });
    const t2 = partial<PaymentTransaction>({ paymentId: 'P', email: 'a@b', saleDateTime: 'sale' });
    const t3 = partial<PaymentTransaction>({});
    expect(cell(c.paymentColumns, 'paymentId', t1)).toBe('INV · T1');
    expect(cell(c.paymentColumns, 'paymentId', t2)).toBe('P');
    expect(cell(c.paymentColumns, 'paymentId', t3)).toBe('—');
    expect(cell(c.paymentColumns, 'customerName', t1)).toBe('Ann · 99');
    expect(cell(c.paymentColumns, 'customerName', t2)).toBe('— · a@b');
    expect(cell(c.paymentColumns, 'transactionAmount', t1)).toBe('₹500.00');
    expect(cell(c.paymentColumns, 'paymentMode', t1)).toBe('UPI');
    expect(cell(c.paymentColumns, 'paymentMode', t3)).toBeTruthy();
    expect(cell(c.paymentColumns, 'status', t1)).toBe('adminFinance.transactionDetail.status.captured');
    expect(cell(c.paymentColumns, 'refundStatus', t1)).toBe('adminFinance.transactionDetail.status.refunded');
    expect(cell(c.paymentColumns, 'refundStatus', t3)).toBe('—');
    expect(cell(c.paymentColumns, 'createdAt', t1)).toBe('F:2026-01-03');
    expect(cell(c.paymentColumns, 'createdAt', t2)).toBe('F:sale');
  });
});

describe('Finance screen template privileges', () => {
  let access: PrivilegeStub;
  let fixture: ComponentFixture<Finance>;
  let c: Finance;

  beforeEach(async () => {
    access = new PrivilegeStub(['ADMIN_PAYOUT_INITIATE', 'ADMIN_INVOICE_GENERATE', 'AUDIT_LOG_EXPORT']);
    const api = { get: vi.fn(() => new Subject()), post: vi.fn(), getBlob: vi.fn() };
    const pay = { getDashboardSummary: vi.fn(() => new Subject()), getTransactions: vi.fn(() => new Subject()) };
    await TestBed.configureTestingModule({
      declarations: [Finance],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: PaymentService, useValue: pay },
        { provide: NotificationService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: Router, useValue: { navigate: vi.fn() } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => null } } } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Finance);
    c = fixture.componentInstance;
    fixture.detectChanges();
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };
  const has = (selector: string) => (fixture.nativeElement as HTMLElement).querySelector(selector) !== null;

  it('shows the payout action only with its privilege', () => {
    c.setTab('payouts');
    redraw();
    expect(has('button[class*="fn-primary-btn"]')).toBe(true);
    access.grant([]);
    redraw();
    expect(has('button[class*="fn-primary-btn"]')).toBe(false);
  });

  it('shows the invoice and audit actions only with their privileges', () => {
    c.setTab('invoices');
    redraw();
    expect(has('button[type="submit"].fn-primary-btn')).toBe(true);
    c.setTab('audit');
    redraw();
    expect(has('button[type="submit"].fn-primary-btn')).toBe(true);
    access.grant([]);
    redraw();
    expect(has('button[type="submit"].fn-primary-btn')).toBe(false);
  });
});
