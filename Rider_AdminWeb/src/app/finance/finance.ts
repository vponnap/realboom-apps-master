import { formatNumber } from '@angular/common';
import { ChangeDetectorRef, Component, Inject, LOCALE_ID, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import {
  ROU_AMOUNT_FALLBACK_CURRENCY, RouAmount, RouAmountLike, RouCommonTableColumn, RouMoneyPipe, RouStatCardItem, RouTimezoneService, rouAmountCode, rouAmountValue, rouCurrencySymbol,
} from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { formatAdminDate } from '../shared/utils/admin-date.helpers';
import {
  PaymentService,
  PaymentDashboardSummary,
  PaymentTransaction,
  PaymentPage,
} from '../shared/services/payment.service';
import {
  PAYMENT_STATUS_META,
  REFUNDABLE_STATUSES,
  STATUS_TONE_CLASS,
} from './transaction-detail/transaction-detail.constants';
import {
  DISPUTE_OPEN_STATUS,
  DISPUTE_TABLE_COLUMNS,
  EARNING_TABLE_COLUMNS,
  EARNINGS_STAT_TILES,
  FINANCE_ENUM_LABEL_KEYS,
  FINANCE_TABS,
  FinanceColumnDef,
  FinanceTab,
  INVOICE_TABLE_COLUMNS,
  OVERVIEW_STAT_TILES,
  PAYMENT_MODE_FALLBACK,
  PAYMENT_STAT_TILES,
  PAYMENT_STATUS_FILTERS,
  PAYMENT_TABLE_COLUMNS,
  PAYOUT_TABLE_COLUMNS,
} from './finance.constants';

/** Spring-style page envelope returned by the finance list endpoints. */
interface FinancePage<T> {
  content?: T[];
  totalElements?: number;
}

export interface PayoutBatch {
  id: string;
  batchReference?: string;
  payoutType?: string;
  status?: string;
  periodFrom?: string;
  periodTo?: string;
  totalAmount?: RouAmount | null;
  beneficiaryCount?: number;
  mode?: string;
}

export interface InvoiceRecord {
  id: string;
  invoiceNumber?: string;
  entityType?: string;
  entityId?: string;
  status?: string;
  weekStartDate?: string;
  weekStart?: string;
  weekEndDate?: string;
  weekEnd?: string;
  grossAmount?: RouAmount | null;
  totalAmount?: RouAmount | null;
}

export interface EarningRecord {
  id?: string;
  rideId?: string;
  referenceId?: string;
  weekStart?: string;
  earnedAt?: string;
  date?: string;
  createdAt?: string;
  grossEarning?: RouAmount | null;
  grossAmount?: RouAmount | null;
  commission?: RouAmount | null;
  platformFee?: RouAmount | null;
  netEarning?: RouAmount | null;
  netAmount?: RouAmount | null;
  status?: string;
}

export interface DisputeRecord {
  id: string;
  beneficiaryType?: string;
  beneficiaryId?: string;
  rideId?: string;
  status?: string;
  claimedAmount?: RouAmount | null;
  reason?: string;
  raisedAt?: string;
  createdAt?: string;
}

/** Error envelope of the admin API (`detail` carries the user-facing message). */
interface ApiErrorResponse {
  error?: { detail?: string };
  message?: string;
}

export interface GstReport {
  total_taxable_turnover: RouAmount | null;
  output_gst_18pct: RouAmount | null;
  input_tax_credit: RouAmount | null;
  net_gst_payable: RouAmount | null;
  gstin: string;
  export_ready: boolean;
}

export interface WeeklyDataPoint {
  week: string;
  gross: RouAmount | null;
  net: RouAmount | null;
}

export interface FinanceOverviewSummary {
  month: string;
  gross_revenue: RouAmount | null;
  platform_commission: RouAmount | null;
  pending_payouts: RouAmount | null;
  pending_beneficiaries: number;
  gst_payable: RouAmount | null;
  net_payout: RouAmount | null;
  open_disputes: number;
  invoice_count: number;
  source: string;
}

export interface FinanceOverview {
  summary: FinanceOverviewSummary;
  weekly_trend: WeeklyDataPoint[];
}

@Component({
  selector: 'app-finance',
  templateUrl: './finance.html',
  styleUrl: './finance.scss',
  standalone: false,
})
export class Finance implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  /** Formats amounts with their currency in the app locale (a legacy bare number in the app currency). */
  private readonly money = new RouMoneyPipe();
  activeTab: FinanceTab = 'overview';

  selectedOverviewMonth = this.currentMonth();
  overviewLoading = false;
  overviewError = false;
  overviewSummary: FinanceOverviewSummary | null = null;
  overviewStatCards: RouStatCardItem[] = [];
  weeklyData: WeeklyDataPoint[] = [];
  lastUpdated: Date | null = null;

  selectedMonth = this.currentMonth();
  gstReport: GstReport | null = null;
  gstLoading = false;
  gstError = false;

  payoutForm!: FormGroup;
  payoutLoading = false;
  payouts: PayoutBatch[] = [];
  payoutDetail: PayoutBatch | null = null;
  payoutColumns: RouCommonTableColumn<PayoutBatch>[] = [];

  invoiceForm!: FormGroup;
  invoiceLoading = false;
  invoices: InvoiceRecord[] = [];
  invoiceDetail: InvoiceRecord | null = null;
  invoiceColumns: RouCommonTableColumn<InvoiceRecord>[] = [];

  earningsForm!: FormGroup;
  earnings: EarningRecord[] = [];
  earningsLoading = false;
  earningColumns: RouCommonTableColumn<EarningRecord>[] = [];

  disputes: DisputeRecord[] = [];
  disputesLoading = false;
  disputesError = false;
  /** Dispute whose resolve form is open under the table (null = none). */
  resolvingDispute: DisputeRecord | null = null;
  resolveForm!: FormGroup;
  disputeColumns: RouCommonTableColumn<DisputeRecord>[] = [];

  auditForm!: FormGroup;
  auditLoading = false;

  // ===== PAYMENTS (Razorpay) =====
  paymentSummary: PaymentDashboardSummary | null = null;
  paymentSummaryLoading = false;
  payments: PaymentTransaction[] = [];
  paymentsLoading = false;
  paymentsError = false;
  paymentsTotalElements = 0;
  paymentsPage = 0;
  paymentsPageSize = 20;
  paymentStatusFilter = '';
  paymentColumns: RouCommonTableColumn<PaymentTransaction>[] = [];

  readonly paymentsPageSizeOptions: number[] = [10, 20, 50, 100];
  get paymentsTotalPages(): number { return Math.max(1, Math.ceil(this.paymentsTotalElements / this.paymentsPageSize)); }

  /** Footer page change; `page` is 0-indexed like `paymentsPage`. */
  paymentsGoToPage(page: number): void {
    if (page !== this.paymentsPage) {
      this.paymentsPage = page;
      this.loadPayments();
    }
  }

  paymentsOnPageSizeChange(size: number): void {
    this.paymentsPageSize = size;
    this.paymentsPage = 0;
    this.loadPayments();
  }

  readonly tabs = FINANCE_TABS;
  readonly paymentStatusFilters = PAYMENT_STATUS_FILTERS;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    private paymentSvc: PaymentService,
    private translate: TranslateService,
    private router: Router,
    private route: ActivatedRoute,
    @Inject(LOCALE_ID) private locale: string,
  ) {}

  ngOnInit(): void {
    const today = new Date();
    const firstOfMonth = new Date(today.getFullYear(), today.getMonth(), 1);
    const todayStr = today.toISOString().slice(0, 10);
    const firstOfMonthStr = firstOfMonth.toISOString().slice(0, 10);

    this.payoutForm = this.fb.group({
      payout_type: ['driver', Validators.required],
      period_from: [firstOfMonthStr, Validators.required],
      period_to: [todayStr, Validators.required],
    });

    this.invoiceForm = this.fb.group({
      entity_type: ['driver', Validators.required],
      entity_id: ['', Validators.required],
      week_start_date: ['', Validators.required],
    });

    this.auditForm = this.fb.group({
      from_date: [''],
      to_date: [''],
      export_format: ['csv', Validators.required],
    });

    this.earningsForm = this.fb.group({
      entity_type: ['driver', Validators.required],
      entity_id: ['', Validators.required],
    });

    this.resolveForm = this.fb.group({
      notes: ['', [Validators.required, Validators.minLength(5)]],
    });

    this.buildColumns();

    // Coming back from the transaction screen lands on the tab it was opened from.
    const requestedTab = this.route.snapshot.queryParamMap.get('tab');
    const startTab = FINANCE_TABS.find((tab) => tab.value === requestedTab);
    if (startTab) {
      this.setTab(startTab.value);
    } else {
      this.loadOverview();
    }
  }

  setTab(tab: string): void {
    this.activeTab = tab as FinanceTab;
    if (tab === 'overview') {
      this.loadOverview();
    } else if (tab === 'gst') {
      this.loadGstReport();
    } else if (tab === 'payouts') {
      this.loadPayouts();
    } else if (tab === 'invoices') {
      this.loadInvoices();
    } else if (tab === 'disputes') {
      this.loadDisputes();
    } else if (tab === 'payments') {
      this.loadPaymentSummary();
      this.loadPayments();
    }
  }

  // ===== OVERVIEW =====

  loadOverview(): void {
    this.overviewLoading = true;
    this.overviewError = false;
    this.api.get<FinanceOverview>('/admin/finance/overview', { month: this.selectedOverviewMonth })
      .pipe(finalize(() => {
        this.overviewLoading = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (data) => {
          this.overviewSummary = data.summary || null;
          this.weeklyData = data.weekly_trend || [];
          this.overviewStatCards = this.buildOverviewCards(this.overviewSummary);
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: () => {
          this.overviewSummary = null;
          this.weeklyData = [];
          this.overviewStatCards = [];
          this.overviewError = true;
          this.notify.error(this.t('overview.loadFailed'));
          this.cdr.detectChanges();
        },
      });
  }

  onOverviewMonthChange(month: string): void {
    this.selectedOverviewMonth = month;
    this.loadOverview();
  }

  get maxWeeklyAmount(): number {
    return Math.max(...this.weeklyData.flatMap(d => [rouAmountValue(d.gross) ?? 0, rouAmountValue(d.net) ?? 0]), 1);
  }

  get chartAxisLabels(): string[] {
    const max = this.maxWeeklyAmount;
    const code = this.weeklyCurrency;
    return [
      this.formatCompactCurrency(0, code),
      this.formatCompactCurrency(Math.round(max / 2), code),
      this.formatCompactCurrency(max, code),
    ];
  }

  /** The currency of the weekly trend (from its first amount; the fallback for legacy bare numbers). */
  private get weeklyCurrency(): string {
    const first = this.weeklyData.find((d) => d.gross !== null && d.gross !== undefined);
    return rouAmountCode(first?.gross, ROU_AMOUNT_FALLBACK_CURRENCY);
  }

  /** Height in px of one weekly bar (160 = the largest amount of the trend). */
  weeklyBarHeight(amount: RouAmount | null): number {
    const max = this.maxWeeklyAmount;
    return max ? ((rouAmountValue(amount) ?? 0) / max) * 160 : 4;
  }

  // ===== GST =====

  loadGstReport(): void {
    this.gstLoading = true;
    this.gstError = false;
    this.api.get<GstReport>('/admin/gst-report', { month: this.selectedMonth })
      .pipe(finalize(() => this.finishLoading('gstLoading')))
      .subscribe({
        next: (data) => {
          this.gstReport = data;
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: () => {
          this.gstReport = null;
          this.gstError = true;
          this.notify.error(this.t('gst.loadFailed'));
          this.cdr.detectChanges();
        },
      });
  }

  onMonthChange(month: string): void {
    this.selectedMonth = month;
    this.loadGstReport();
  }

  exportGstr1(): void {
    if (!this.gstReport) {
      this.notify.error(this.t('gst.noData'));
      return;
    }
    const gst = this.gstReport;
    const csv = [
      'Metric,Value',
      `Currency,${rouAmountCode(gst.total_taxable_turnover, ROU_AMOUNT_FALLBACK_CURRENCY)}`,
      `Total Taxable Turnover,${rouAmountValue(gst.total_taxable_turnover) ?? ''}`,
      `Output GST @18%,${rouAmountValue(gst.output_gst_18pct) ?? ''}`,
      `Input Tax Credit,${rouAmountValue(gst.input_tax_credit) ?? ''}`,
      `Net GST Payable,${rouAmountValue(gst.net_gst_payable) ?? ''}`,
      `GSTIN,${gst.gstin}`,
    ].join('\n');

    const blob = new Blob([csv], { type: 'text/csv' });
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `gstr1_${this.selectedMonth}.csv`;
    link.click();
    window.URL.revokeObjectURL(url);
  }

  get gstMetrics(): { label: string; value: string; highlight: boolean }[] {
    if (!this.gstReport) return [];
    const gst = this.gstReport;
    return [
      { label: this.t('gst.turnover'), value: this.formatCompactCurrency(gst.total_taxable_turnover), highlight: false },
      { label: this.t('gst.outputGst'), value: this.formatCompactCurrency(gst.output_gst_18pct), highlight: false },
      { label: this.t('gst.itc'), value: this.formatCompactCurrency(gst.input_tax_credit), highlight: false },
      { label: this.t('gst.netPayable'), value: this.formatCompactCurrency(gst.net_gst_payable), highlight: true },
      { label: this.t('gst.gstin'), value: gst.gstin, highlight: false },
      { label: this.t('gst.readiness'), value: this.t(gst.export_ready ? 'common.yes' : 'common.no'), highlight: false },
    ];
  }

  // ===== PAYOUTS =====

  initiatePayouts(): void {
    if (this.payoutForm.invalid) {
      this.payoutForm.markAllAsTouched();
      this.notify.error(this.t('payouts.fillAll'));
      return;
    }
    this.payoutLoading = true;
    const { payout_type, period_from, period_to } = this.payoutForm.value;
    const payload = {
      payoutType: payout_type,
      beneficiaryIds: [],
      periodFrom: period_from,
      periodTo: period_to,
      mode: 'razorpay_payout',
    };
    this.api.post<unknown>('/admin/payouts/initiate', payload).subscribe({
      next: () => {
        this.notify.success(this.t('payouts.success'));
        this.cdr.detectChanges();
        this.loadPayouts();
        this.loadOverview();
      },
      error: (err: ApiErrorResponse) => {
        this.notify.error(err?.error?.detail || this.t('payouts.failed'));
        this.cdr.detectChanges();
      },
    }).add(() => this.finishLoading('payoutLoading'));
  }

  loadPayouts(): void {
    this.api.get<FinancePage<PayoutBatch>>('/admin/payouts', { page: 0, size: 20 }).subscribe({
      next: (res) => {
        this.payouts = res.content || [];
        this.cdr.detectChanges();
      },
      error: () => { this.payouts = []; this.cdr.detectChanges(); },
    });
  }

  viewPayout(id: string): void {
    this.api.get<PayoutBatch>(`/admin/payouts/${id}`).subscribe({
      next: (res) => {
        this.payoutDetail = res;
        this.cdr.detectChanges();
      },
      error: (err: ApiErrorResponse) => this.notify.error(err?.error?.detail || this.t('payouts.loadFailed')),
    });
  }

  dismissPayoutDetail(): void {
    this.payoutDetail = null;
  }

  get pendingPayoutsAmount(): string {
    return this.overviewSummary
      ? this.formatCompactCurrency(this.overviewSummary.pending_payouts)
      : '—';
  }

  get payoutPeriodLabel(): string {
    const { period_from, period_to } = this.payoutForm?.value || {};
    if (!period_from || !period_to) return '—';
    const fmt = (d: string) => formatAdminDate(this.rouTimezone, d);
    return `${fmt(period_from)} – ${fmt(period_to)}`;
  }

  // ===== INVOICES =====

  generateInvoice(): void {
    if (this.invoiceForm.invalid) {
      this.invoiceForm.markAllAsTouched();
      this.notify.error(this.t('invoices.fillAll'));
      return;
    }
    this.invoiceLoading = true;
    const payload = this.invoiceForm.value;

    this.api.post<{ invoice_id: string }>('/admin/invoices/generate', {
      entityType: payload.entity_type,
      entityId: payload.entity_id,
      weekStartDate: payload.week_start_date,
    }).subscribe({
      next: (res) => {
        if (!res.invoice_id) {
          this.invoiceLoading = false;
          this.notify.error(this.t('invoices.noId'));
          this.cdr.detectChanges();
          return;
        }
        this.api.getBlob(`/admin/invoices/${res.invoice_id}/pdf`).subscribe({
          next: (blob) => {
            this.invoiceLoading = false;
            this.notify.success(this.t('invoices.success'));
            this.loadInvoices();
            this.cdr.detectChanges();
            const url = window.URL.createObjectURL(blob);
            window.open(url, '_blank');
            window.URL.revokeObjectURL(url);
          },
          error: () => {
            this.invoiceLoading = false;
            this.notify.error(this.t('invoices.pdfFailed'));
            this.cdr.detectChanges();
          },
        });
      },
      error: (err: ApiErrorResponse) => {
        this.invoiceLoading = false;
        const msg = err?.error?.detail || err?.message || this.t('invoices.generationFailed');
        this.notify.error(msg);
        this.cdr.detectChanges();
      },
    });
  }

  loadInvoices(): void {
    this.api.get<FinancePage<InvoiceRecord>>('/admin/invoices', { page: 0, size: 20 }).subscribe({
      next: (res) => {
        this.invoices = res.content || [];
        this.cdr.detectChanges();
      },
      error: () => { this.invoices = []; this.cdr.detectChanges(); },
    });
  }

  viewInvoice(id: string): void {
    this.api.get<InvoiceRecord>(`/admin/invoices/${id}`).subscribe({
      next: (res) => {
        this.invoiceDetail = res;
        this.cdr.detectChanges();
      },
      error: (err: ApiErrorResponse) => this.notify.error(err?.error?.detail || this.t('invoices.loadFailed')),
    });
  }

  dismissInvoiceDetail(): void {
    this.invoiceDetail = null;
  }

  downloadInvoicePdf(id: string): void {
    this.api.getBlob(`/admin/invoices/${id}/pdf`).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `invoice_${id}.pdf`;
        link.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => this.notify.error(this.t('invoices.downloadFailed')),
    });
  }

  // ===== EARNINGS =====

  loadEarnings(): void {
    if (this.earningsForm.invalid) {
      this.earningsForm.markAllAsTouched();
      return;
    }
    const { entity_type, entity_id } = this.earningsForm.value;
    this.earningsLoading = true;
    this.earnings = [];
    this.api.get<EarningRecord[]>(`/admin/earnings/${entity_type}/${entity_id}`)
      .pipe(finalize(() => this.finishLoading('earningsLoading')))
      .subscribe({
        next: (res) => { this.earnings = res || []; this.cdr.detectChanges(); },
        error: (err: ApiErrorResponse) => {
          this.earnings = [];
          this.notify.error(err?.error?.detail || this.t('earnings.loadFailed'));
          this.cdr.detectChanges();
        },
      });
  }

  /** Client-side sums of the loaded earnings (amount values; the currency is {@link earningsCurrency}). */
  get earningsTotals(): { gross: number; commission: number; net: number } {
    return this.earnings.reduce<{ gross: number; commission: number; net: number }>(
      (acc, e) => ({
        gross: acc.gross + (rouAmountValue(e.grossEarning ?? e.grossAmount) ?? 0),
        commission: acc.commission + (rouAmountValue(e.commission ?? e.platformFee) ?? 0),
        net: acc.net + (rouAmountValue(e.netEarning ?? e.netAmount) ?? 0),
      }),
      { gross: 0, commission: 0, net: 0 },
    );
  }

  /** The currency of the loaded earnings (from the first amount there is; the fallback for legacy bare numbers). */
  get earningsCurrency(): string {
    const first = this.earnings
      .map((e) => e.grossEarning ?? e.grossAmount ?? e.netEarning ?? e.netAmount)
      .find((amount) => amount !== null && amount !== undefined);
    return rouAmountCode(first, ROU_AMOUNT_FALLBACK_CURRENCY);
  }

  get earningsStatCards(): RouStatCardItem[] {
    const totals = this.earningsTotals;
    const values = [totals.gross, totals.commission, totals.net];
    const code = this.earningsCurrency;
    return EARNINGS_STAT_TILES.map((tile, i) => ({
      label: this.translate.instant(tile.labelKey),
      value: this.formatCompactCurrency(values[i], code),
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  // ===== DISPUTES =====

  loadDisputes(): void {
    this.disputesLoading = true;
    this.disputesError = false;
    this.api.get<FinancePage<DisputeRecord>>('/admin/disputes', { page: 0, size: 20 })
      .pipe(finalize(() => this.finishLoading('disputesLoading')))
      .subscribe({
        next: (res) => {
          this.disputes = res.content || [];
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: () => {
          this.disputes = [];
          this.disputesError = true;
          this.cdr.detectChanges();
        },
      });
  }

  canResolveDispute(dispute: DisputeRecord): boolean {
    return (dispute.status || '').toUpperCase() === DISPUTE_OPEN_STATUS;
  }

  isResolving(dispute: DisputeRecord): boolean {
    return this.resolvingDispute?.id === dispute.id;
  }

  startResolve(dispute: DisputeRecord): void {
    this.resolvingDispute = dispute;
    this.resolveForm.reset({ notes: '' });
  }

  cancelResolve(): void {
    this.resolvingDispute = null;
    this.resolveForm.reset();
  }

  submitResolve(dispute: DisputeRecord): void {
    if (this.resolveForm.invalid) {
      this.resolveForm.markAllAsTouched();
      return;
    }
    this.api.post(`/admin/disputes/${dispute.id}/resolve`, { notes: this.resolveForm.value.notes }).subscribe({
      next: () => {
        this.notify.success(this.t('disputes.resolved'));
        this.resolvingDispute = null;
        this.resolveForm.reset();
        this.cdr.detectChanges();
        this.loadDisputes();
        this.loadOverview();
      },
      error: (err: ApiErrorResponse) => {
        this.notify.error(err?.error?.detail || this.t('disputes.resolveFailed'));
        this.cdr.detectChanges();
      },
    });
  }

  // ===== AUDIT =====

  exportAudit(): void {
    const { from_date, to_date } = this.auditForm.value;
    this.auditLoading = true;

    // Central audit trail (Rider_AuditService, /api/v1/audit/events/export): CSV only, filtered by ISO instants.
    const params: Record<string, string> = {};
    if (from_date) params['from'] = `${from_date}T00:00:00Z`;
    if (to_date) params['to'] = `${to_date}T23:59:59.999Z`;

    this.api.getBlob('/audit/events/export', params)
      .pipe(finalize(() => this.finishLoading('auditLoading')))
      .subscribe({
        next: (blob) => {
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          link.download = 'audit_export.csv';
          document.body.appendChild(link);
          link.click();
          document.body.removeChild(link);
          window.URL.revokeObjectURL(url);
          this.notify.success(this.t('audit.downloaded'));
        },
        error: () => {
          this.notify.error(this.t('audit.failed'));
        },
      });
  }

  // ===== PAYMENTS (Razorpay) =====

  loadPaymentSummary(): void {
    this.paymentSummaryLoading = true;
    this.paymentSvc.getDashboardSummary()
      .pipe(finalize(() => { this.paymentSummaryLoading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (data) => { this.paymentSummary = data; this.cdr.detectChanges(); },
        error: () => { this.paymentSummary = null; this.cdr.detectChanges(); },
      });
  }

  loadPayments(): void {
    this.paymentsLoading = true;
    this.paymentsError = false;
    this.paymentSvc.getTransactions({
      page: this.paymentsPage,
      size: this.paymentsPageSize,
      status: this.paymentStatusFilter || undefined,
    })
      .pipe(finalize(() => { this.paymentsLoading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (page) => {
          this.payments = page?.content ?? [];
          this.paymentsTotalElements = page?.totalElements ?? 0;
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: () => {
          this.payments = [];
          this.paymentsError = true;
          this.notify.error(this.t('payments.loadFailed'));
          this.cdr.detectChanges();
        },
      });
  }

  onPaymentStatusFilter(status: string): void {
    this.paymentStatusFilter = status;
    this.paymentsPage = 0;
    this.loadPayments();
  }

  /** Badge colour for a Rider_PaymentService payment status (CAPTURED, SETTLED, FAILED, ...). */
  paymentStatusClass(status: string | null | undefined): string {
    const meta = status ? PAYMENT_STATUS_META[status.toUpperCase()] : undefined;
    return meta ? STATUS_TONE_CLASS[meta.tone] : 'badge-default';
  }

  paymentStatusLabel(status: string | null | undefined): string {
    const meta = status ? PAYMENT_STATUS_META[status.toUpperCase()] : undefined;
    return meta ? this.translate.instant(meta.labelKey) : status || '—';
  }

  canRefundPayment(tx: PaymentTransaction): boolean {
    return REFUNDABLE_STATUSES.includes((tx.status || '').toUpperCase());
  }

  /** Opens the full transaction screen; `refund` expands its refund form straight away. */
  openTransaction(tx: PaymentTransaction, action?: 'refund'): void {
    this.router.navigate(['transactions', tx.paymentId || tx.id], {
      relativeTo: this.route,
      queryParams: action ? { action } : undefined,
    });
  }

  get paymentSuccessRate(): string {
    if (!this.paymentSummary) return '0%';
    return `${(this.paymentSummary.successRate * 100).toFixed(1)}%`;
  }

  /** Razorpay headline tiles; the former sub-line (counts) is folded into the label. */
  get paymentStatCards(): RouStatCardItem[] {
    const s = this.paymentSummary;
    if (!s) return [];
    const [txTile, successTile, refundTile, rateTile] = PAYMENT_STAT_TILES;
    return [
      {
        label: `${this.translate.instant(txTile.labelKey)} · ${this.t('payments.viaRazorpay')}`,
        value: formatNumber(s.totalTransactions || 0, this.locale),
        icon: txTile.icon,
        tone: txTile.tone,
      },
      {
        label: `${this.translate.instant(successTile.labelKey)} · ${this.t('payments.paymentsCount', { count: s.successCount })}`,
        value: this.formatCompactCurrency(s.successAmount),
        icon: successTile.icon,
        tone: successTile.tone,
      },
      {
        label: `${this.translate.instant(refundTile.labelKey)} · ${this.t('payments.totalRefunds')}`,
        value: this.formatCompactCurrency(s.refundedAmount),
        icon: refundTile.icon,
        tone: refundTile.tone,
      },
      {
        label: `${this.translate.instant(rateTile.labelKey)} · ${this.t('payments.failedCount', { count: s.failedCount })}`,
        value: this.paymentSuccessRate,
        icon: rateTile.icon,
        tone: rateTile.tone,
      },
    ];
  }

  // ===== HELPERS =====

  get pendingBeneficiariesLabel(): string {
    const count = this.overviewSummary?.pending_beneficiaries || 0;
    return this.t(count === 1 ? 'overview.cards.beneficiaryOne' : 'overview.cards.beneficiaryOther', { count });
  }

  /** An amount with its currency (`code` for a legacy bare number, else the app currency); zero when there is none. */
  formatCurrency(amount: RouAmountLike, code?: string | null): string {
    return this.money.transform(rouAmountValue(amount) ?? 0, rouAmountCode(amount, code) || null);
  }

  /** An amount shortened to K / L / Cr with its currency symbol; below 1,000 it is written in full. */
  formatCompactCurrency(amount: RouAmountLike, code?: string | null): string {
    const value = rouAmountValue(amount) ?? 0;
    const currency = rouAmountCode(amount, code) || ROU_AMOUNT_FALLBACK_CURRENCY;
    const symbol = rouCurrencySymbol(currency, this.locale);
    if (Math.abs(value) >= 10000000) {
      return `${symbol}${(value / 10000000).toFixed(2)}Cr`;
    }
    if (Math.abs(value) >= 100000) {
      return `${symbol}${(value / 100000).toFixed(2)}L`;
    }
    if (Math.abs(value) >= 1000) {
      return `${symbol}${(value / 1000).toFixed(1)}K`;
    }
    return this.formatCurrency(value, currency);
  }

  formatDate(dateStr: string | undefined | null): string {
    if (!dateStr) return '—';
    try {
      return formatAdminDate(this.rouTimezone, dateStr) || dateStr;
    } catch {
      return dateStr;
    }
  }

  /** Translated label for a backend enum code (status, entity type); unknown codes pass through. */
  statusLabel(status: string | null | undefined): string {
    return this.enumLabel(status);
  }

  enumLabel(code: string | null | undefined): string {
    if (!code) return '—';
    const key = FINANCE_ENUM_LABEL_KEYS[code.toLowerCase()];
    return key ? this.translate.instant(key) : code;
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key.startsWith('adminFinance.') ? key : `adminFinance.${key}`, params);
  }

  statusClass(status: string): string {
    const s = (status || '').toLowerCase();
    if (s === 'open') return 'badge-open';
    if (s === 'resolved' || s === 'settled' || s === 'success' || s === 'processed') return 'badge-success';
    if (s === 'pending' || s === 'initiated') return 'badge-pending';
    if (s === 'failed' || s === 'rejected') return 'badge-failed';
    return 'badge-default';
  }

  /** Overview headline tiles; the former sub-line (source, share, count, month) is folded into the label. */
  private buildOverviewCards(summary: FinanceOverviewSummary | null): RouStatCardItem[] {
    if (!summary) return [];
    const [revenueTile, commissionTile, payoutTile, gstTile] = OVERVIEW_STAT_TILES;
    return [
      {
        label: `${this.t('overview.cards.grossRevenue', { month: summary.month })} · ${this.t(summary.source === 'earnings' ? 'overview.cards.fromEarnings' : 'overview.cards.fromRides')}`,
        value: this.formatCompactCurrency(summary.gross_revenue),
        icon: revenueTile.icon,
        tone: revenueTile.tone,
      },
      {
        label: `${this.t('overview.cards.platformCommission')} · ${this.t('overview.cards.commissionPct', { pct: this.commissionPercent(summary) })}`,
        value: this.formatCompactCurrency(summary.platform_commission),
        icon: commissionTile.icon,
        tone: commissionTile.tone,
      },
      {
        label: `${this.t('overview.cards.pendingPayouts')} · ${this.pendingBeneficiariesLabel}`,
        value: this.formatCompactCurrency(summary.pending_payouts),
        icon: payoutTile.icon,
        tone: payoutTile.tone,
      },
      {
        label: `${this.t('overview.cards.gstPayable')} · ${summary.month}`,
        value: this.formatCompactCurrency(summary.gst_payable),
        icon: gstTile.icon,
        tone: gstTile.tone,
      },
    ];
  }

  /** Column definitions for every list on the screen; headings are translated once here. */
  private buildColumns(): void {
    const none = '—';
    const dash = (value: string | undefined | null): string => value || none;

    this.payoutColumns = this.columnsFor<PayoutBatch>(PAYOUT_TABLE_COLUMNS, {
      batchReference: (p) => dash(p.batchReference || p.id),
      payoutType: (p) => this.enumLabel(p.payoutType),
      status: (p) => this.statusLabel(p.status),
      periodFrom: (p) => this.formatPeriod(p.periodFrom, p.periodTo),
      totalAmount: (p) => this.formatCurrency(p.totalAmount),
    });

    this.invoiceColumns = this.columnsFor<InvoiceRecord>(INVOICE_TABLE_COLUMNS, {
      invoiceNumber: (inv) => dash(inv.invoiceNumber || inv.id),
      entityId: (inv) => [this.enumLabel(inv.entityType), inv.entityId].filter(Boolean).join(' · '),
      weekStartDate: (inv) => this.formatDate(inv.weekStartDate || inv.weekStart),
      status: (inv) => this.statusLabel(inv.status),
      totalAmount: (inv) => this.formatCurrency(inv.totalAmount),
    });

    this.earningColumns = this.columnsFor<EarningRecord>(EARNING_TABLE_COLUMNS, {
      rideId: (e) => dash(e.rideId || e.referenceId || e.id),
      weekStart: (e) => this.formatDate(e.weekStart || e.earnedAt || e.date || e.createdAt),
      grossEarning: (e) => this.formatCurrency(e.grossEarning ?? e.grossAmount),
      commission: (e) => this.formatCurrency(e.commission ?? e.platformFee),
      netEarning: (e) => this.formatCurrency(e.netEarning ?? e.netAmount),
      status: (e) => this.statusLabel(e.status),
    });

    this.disputeColumns = this.columnsFor<DisputeRecord>(DISPUTE_TABLE_COLUMNS, {
      beneficiaryId: (d) => [this.enumLabel(d.beneficiaryType), d.beneficiaryId].filter(Boolean).join(' · '),
      rideId: (d) => dash(d.rideId),
      status: (d) => this.statusLabel(d.status),
      claimedAmount: (d) => this.formatCurrency(d.claimedAmount),
      reason: (d) => dash(d.reason),
      raisedAt: (d) => this.formatDate(d.raisedAt || d.createdAt),
    });

    this.paymentColumns = this.columnsFor<PaymentTransaction>(PAYMENT_TABLE_COLUMNS, {
      paymentId: (tx) => [tx.invoiceNumber || tx.paymentId || none, tx.transactionId].filter(Boolean).join(' · '),
      customerName: (tx) => `${dash(tx.customerName)} · ${dash(tx.mobile || tx.email)}`,
      transactionAmount: (tx) => this.formatCurrency(tx.transactionAmount),
      paymentMode: (tx) => tx.paymentMode || PAYMENT_MODE_FALLBACK,
      status: (tx) => this.paymentStatusLabel(tx.status),
      refundStatus: (tx) => (tx.refundStatus ? this.paymentStatusLabel(tx.refundStatus) : none),
      createdAt: (tx) => this.formatDate(tx.createdAt || tx.saleDateTime),
    });
  }

  private columnsFor<T extends object>(
    defs: readonly FinanceColumnDef[],
    renders: Record<string, (row: T) => string>,
  ): RouCommonTableColumn<T>[] {
    return defs.map((def) => ({
      key: def.key,
      label: this.translate.instant(def.labelKey),
      render: renders[def.key],
    }));
  }

  private formatPeriod(from?: string, to?: string): string {
    if (!from) return '—';
    return to ? `${this.formatDate(from)} – ${this.formatDate(to)}` : this.formatDate(from);
  }

  private commissionPercent(summary: FinanceOverviewSummary): string {
    const gross = rouAmountValue(summary.gross_revenue);
    if (!gross) return '0';
    return (((rouAmountValue(summary.platform_commission) ?? 0) / gross) * 100).toFixed(1);
  }

  private currentMonth(): string {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
  }

  private finishLoading(flag: 'gstLoading' | 'payoutLoading' | 'auditLoading' | 'earningsLoading' | 'disputesLoading'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }
}
