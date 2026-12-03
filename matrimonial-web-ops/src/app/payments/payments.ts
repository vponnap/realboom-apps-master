import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { amountTextParams } from '../shared/utils/table-cells';
import { merge } from 'rxjs';

import {
  OpsPaymentTransaction,
  Page,
  PaymentGatewayType,
  PaymentStatus,
  PaymentTransactionType,
  Refund,
  RefundMode,
} from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import {
  PAYMENT_DELETED_PROFILE_KEY,
  PAYMENT_GATEWAYS,
  PAYMENT_STATUSES,
  PAYMENT_TYPES,
  PAYMENTS_EMPTY_MESSAGE_KEY,
  PAYMENTS_I18N,
  PAYMENTS_LOAD_ERROR_KEY,
  PAYMENTS_PAGE_SIZE_OPTIONS,
  PAYMENTS_PRIVILEGES,
  buildPaymentsColumns,
  codeLabel,
} from './payments.constants';

/**
 * The payment console. Ops previously had no way to see a single transaction, which made the
 * commonest support case - "I paid and got nothing, here's my reference" - unanswerable.
 *
 * Note what this screen deliberately cannot do: mark a payment paid without saying why, or
 * refund without a reason. Both go through a confirm dialog that requires text, because both
 * move real money or hand out paid entitlements on a human's say-so.
 */
@Component({
  selector: 'app-payments',
  standalone: false,
  templateUrl: './payments.html',
  styleUrl: './payments.scss',
})
export class Payments implements OnInit {
  readonly statuses = PAYMENT_STATUSES;
  readonly types = PAYMENT_TYPES;
  readonly gateways = PAYMENT_GATEWAYS;
  readonly emptyMessageKey = PAYMENTS_EMPTY_MESSAGE_KEY;
  readonly sizeOptions = PAYMENTS_PAGE_SIZE_OPTIONS;
  readonly deletedProfileKey = PAYMENT_DELETED_PROFILE_KEY;

  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);

  /** Privilege codes the template gates each change action with. */
  readonly privileges = PAYMENTS_PRIVILEGES;

  /** Rebuilt whenever the language (or the portal's bundle for it) changes, since headings are pre-translated strings. */
  columns = buildPaymentsColumns(this.translate);

  payments: OpsPaymentTransaction[] = [];
  loading = false;
  /** Translation key of the load error, or null. */
  errorKey: string | null = null;

  filterStatus: PaymentStatus | '' = '';
  filterType: PaymentTransactionType | '' = '';
  filterGateway: PaymentGatewayType | '' = '';
  filterProfileId = '';

  page = 0;
  size = 20;
  hasMore = false;
  totalItems = 0;

  /** Which row is expanded; only one at a time, so the table stays readable. */
  expandedId: string | null = null;
  busyId: string | null = null;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.columns = buildPaymentsColumns(this.translate);
      });
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorKey = null;
    const params: Record<string, string | number> = { page: this.page, size: this.size };
    if (this.filterStatus) params['status'] = this.filterStatus;
    if (this.filterType) params['type'] = this.filterType;
    if (this.filterGateway) params['gatewayType'] = this.filterGateway;
    if (this.filterProfileId.trim()) params['profileId'] = this.filterProfileId.trim();

    this.api.get<Page<OpsPaymentTransaction>>('/ops/payments', params).subscribe({
      next: (result) => {
        this.payments = result.content;
        this.hasMore = !result.last;
        this.totalItems = result.totalElements;
        this.loading = false;
      },
      error: () => {
        this.errorKey = PAYMENTS_LOAD_ERROR_KEY;
        this.loading = false;
      },
    });
  }

  applyFilters(): void {
    this.page = 0;
    this.load();
  }

  clearFilters(): void {
    this.filterStatus = '';
    this.filterType = '';
    this.filterGateway = '';
    this.filterProfileId = '';
    this.applyFilters();
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }

  toggleExpanded(payment: OpsPaymentTransaction): void {
    this.expandedId = this.expandedId === payment.id ? null : payment.id;
  }

  /** The payment whose detail panel is open, re-read from the list so a re-check or override shows fresh data. */
  get expandedPayment(): OpsPaymentTransaction | null {
    return this.payments.find((payment) => payment.id === this.expandedId) ?? null;
  }

  /** Asks the gateway what really happened - the non-destructive way to settle a stuck payment. */
  recheck(payment: OpsPaymentTransaction): void {
    if (!this.access.can(PAYMENTS_PRIVILEGES.recheck)) return;
    this.busyId = payment.id;
    this.api.post<OpsPaymentTransaction>(`/ops/payments/${payment.id}/recheck`).subscribe({
      next: (updated) => {
        this.busyId = null;
        this.replace(updated);
        this.toast.success(this.t('recheckResult', { status: this.statusLabel(updated.status) }));
      },
      error: () => {
        this.busyId = null;
        this.toast.error(this.t('recheckFailed'));
      },
    });
  }

  /**
   * The escape hatch. Worth being blunt in the confirm copy: this hands out or withdraws paid
   * entitlements without a payment behind it, and it is recorded against the ops user.
   */
  override(payment: OpsPaymentTransaction, status: PaymentStatus): void {
    if (!this.access.can(PAYMENTS_PRIVILEGES.overrideStatus)) return;
    this.appDialog
      .confirm({
        icon: 'bi-exclamation-triangle',
        title: this.t('override.title', { status: this.statusLabel(status) }),
        message: this.t('override.message'),
        confirmLabel: this.t('override.confirm', { status: this.statusLabel(status) }),
        destructive: true,
        withNotes: true,
        notesLabel: this.t('override.reason'),
        notesRequired: true,
      })
      .subscribe((reason) => {
        if (!reason) return;
        this.busyId = payment.id;
        this.api
          .post<OpsPaymentTransaction>(`/ops/payments/${payment.id}/status`, { status, reason })
          .subscribe({
            next: (updated) => {
              this.busyId = null;
              this.replace(updated);
              this.toast.success(this.t('override.done', { status: this.statusLabel(status) }));
            },
            error: () => {
              this.busyId = null;
              this.toast.error(this.t('override.failed'));
            },
          });
      });
  }

  refund(payment: OpsPaymentTransaction, mode: RefundMode): void {
    if (!this.access.can(PAYMENTS_PRIVILEGES.refund)) return;
    const viaGateway = mode === 'GATEWAY';
    this.appDialog
      .confirm({
        icon: 'bi-arrow-counterclockwise',
        title: this.t(viaGateway ? 'refundDialog.titleGateway' : 'refundDialog.titleManual', {
          ...amountTextParams(payment.amount),
        }),
        message: this.t(viaGateway ? 'refundDialog.messageGateway' : 'refundDialog.messageManual'),
        confirmLabel: this.t(viaGateway ? 'refundDialog.confirmGateway' : 'refundDialog.confirmManual'),
        destructive: true,
        withNotes: true,
        notesLabel: this.t('refundDialog.reason'),
        notesRequired: true,
      })
      .subscribe((reason) => {
        if (!reason) return;
        this.busyId = payment.id;
        this.api.post<Refund>(`/ops/payments/${payment.id}/refund`, { mode, reason }).subscribe({
          next: (refund) => {
            this.busyId = null;
            this.toast.success(refund.entitlementOutcome ?? this.t('refundDialog.recorded'));
            this.load();
          },
          error: (error: unknown) => {
            this.busyId = null;
            this.toast.error(this.refundError(error));
          },
        });
      });
  }

  /**
   * A refused refund usually says something ops can act on - most often "this gateway has no
   * refund integration, do it in the provider dashboard and record it here" - so the server's
   * own message is surfaced rather than a generic failure.
   */
  private refundError(error: unknown): string {
    const message = (error as { error?: { message?: string } })?.error?.message;
    return message ?? this.t('refundDialog.failed');
  }

  private replace(updated: OpsPaymentTransaction): void {
    this.payments = this.payments.map((payment) => (payment.id === updated.id ? updated : payment));
  }

  /** The {{currency}} {{amount}} {{status}} values of a refund's summary line. */
  refundSummaryParams(refund: Refund): { currency: string; amount: string; status: string } {
    return { ...amountTextParams(refund.amount), status: this.statusLabel(refund.status) };
  }

  /** Translated label of an API payment/refund status; the raw code when the bundle has none. */
  statusLabel(code: string): string {
    return codeLabel(this.translate, 'statuses', code);
  }

  /** Translated gateway name; the raw code when the bundle has none. */
  gatewayLabel(code: string): string {
    return codeLabel(this.translate, 'gateways', code);
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(`${PAYMENTS_I18N}.${key}`, params) as string;
  }

  canRefund(payment: OpsPaymentTransaction): boolean {
    return payment.status === 'SUCCEEDED' && !payment.refund;
  }
}
