import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject, Subscription, timer } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { formatTrainMoney } from '../bookings/bookings.service';
import {
  IRCTC_STATUS_TONES,
  OUTCOME_LABEL_KEYS,
  OUTCOME_TONES,
  PERMISSION_CONFIG,
  PERMISSION_REFUNDS,
  QUEUE_DEFAULT_PAGE_SIZE,
  QUEUE_DEFAULT_STATUS,
  QUEUE_IRCTC_STATUSES,
  QUEUE_PAGE_SIZES,
  RECONCILIATION_AUTO_REFRESH_DEFAULT,
  RECON_CELL_SEPARATOR,
  RECON_COUNT_UNKNOWN,
  RECON_DATE_TIME_FORMAT,
  RECON_EMPTY_KEYS,
  RECON_PENDING_COLUMNS,
  RECON_QUEUE_COLUMNS,
  RECON_SHORT_DATE_FORMAT,
  RECON_SHORT_DATE_TIME_FORMAT,
  RECON_STAT_CARDS,
  RECON_UNVERIFIED_COLUMNS,
  ReconColumnDef,
  RECONCILIATION_REFRESH_MS,
  RECONCILIATION_TABS,
  RECON_STATUS_LABEL_KEYS,
  RECON_STATUS_MANUAL_REVIEW,
  RECON_STATUS_TONES,
} from './reconciliation.constants';
import {
  ReconciliationOutcome,
  ReconciliationPendingItem,
  ReconciliationQueueItem,
  ReconciliationStatus,
  ReconciliationTab,
  UnverifiedPayment,
} from './reconciliation.models';
import { TrainReconciliationService, intervalSeconds } from './reconciliation.service';

/** Reconciliation overview: job status with pause/resume, awaiting-IRCTC list, queue (incl. manual review), unverified payments. */
@Component({
  selector: 'app-train-admin-reconciliation',
  standalone: false,
  templateUrl: './reconciliation.html',
  styleUrl: './reconciliation.scss',
})
export class TrainAdminReconciliation implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainReconciliationService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  readonly translate = inject(TranslateService);
  private readonly auth = inject(AuthService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private pollSub: Subscription | null = null;

  readonly tabs = RECONCILIATION_TABS;
  readonly queueStatuses = QUEUE_IRCTC_STATUSES;
  readonly queuePageSizes: number[] = [...QUEUE_PAGE_SIZES];
  /** Tabs whose data has been fetched at least once (their counts are known). */
  private readonly loadedTabs = new Set<ReconciliationTab>();

  readonly pendingColumns: RouCommonTableColumn<ReconciliationPendingItem>[] = this.buildColumns(RECON_PENDING_COLUMNS, {
    pnr: (row) => this.bookingCell(row.pnr, row.bookingId),
    capturedAt: (row) => this.dateCell(row.capturedAt, RECON_DATE_TIME_FORMAT),
    amount: (row) => formatTrainMoney(row.amount),
  });
  readonly queueColumns: RouCommonTableColumn<ReconciliationQueueItem>[] = this.buildColumns(RECON_QUEUE_COLUMNS, {
    pnr: (row) => this.bookingCell(row.pnr, row.bookingId),
    clientTxnId: (row) => row.clientTxnId ?? '',
    irctcStatus: (row) => row.irctcStatus ?? '',
    reconciliationStatus: (row) => this.reconLabel(row.reconciliationStatus),
    lastCheckedAt: (row) => this.dateCell(row.lastCheckedAt, RECON_SHORT_DATE_TIME_FORMAT),
    nextCheckAt: (row) => this.dateCell(row.nextCheckAt, RECON_SHORT_DATE_TIME_FORMAT),
    notes: (row) => row.notes ?? '',
    refundFlaggedAt: (row) => this.dateCell(row.refundFlaggedAt, RECON_SHORT_DATE_FORMAT),
  });
  readonly unverifiedColumns: RouCommonTableColumn<UnverifiedPayment>[] = this.buildColumns(RECON_UNVERIFIED_COLUMNS, {
    bookingId: (row) => String(row.bookingId),
    clientTxnId: (row) => row.clientTxnId ?? '',
    razorpayOrderId: (row) => row.razorpayOrderId ?? '',
    amount: (row) => formatTrainMoney(row.amount),
    createdAt: (row) => this.dateCell(row.createdAt, RECON_DATE_TIME_FORMAT),
  });

  tab: ReconciliationTab = 'pending';
  status: ReconciliationStatus | null = null;
  statusError = '';
  toggling = false;
  /** Inline pause/resume confirmation is showing. */
  confirmingToggle = false;
  autoRefresh = RECONCILIATION_AUTO_REFRESH_DEFAULT;
  lastUpdated: Date | null = null;

  pending: ReconciliationPendingItem[] = [];
  unverified: UnverifiedPayment[] = [];
  queue: ReconciliationQueueItem[] = [];
  queueTotal = 0;
  queuePage = 1;
  queuePageSize = QUEUE_DEFAULT_PAGE_SIZE;
  queueStatus = QUEUE_DEFAULT_STATUS;
  manualReviewOnly = false;

  loading = false;
  loadError = '';
  retryingId: number | null = null;
  lastOutcome: ReconciliationOutcome | null = null;

  get canRetry(): boolean {
    return this.auth.canAccess(PERMISSION_REFUNDS);
  }

  get canToggle(): boolean {
    return this.auth.canAccess(PERMISSION_CONFIG);
  }

  get queueRows(): ReconciliationQueueItem[] {
    return this.manualReviewOnly ? this.queue.filter((q) => q.reconciliationStatus === RECON_STATUS_MANUAL_REVIEW) : this.queue;
  }

  /** Headline cards: one per tab with the count its last response returned. */
  get statCards(): RouStatCardItem[] {
    return RECON_STAT_CARDS.map((card) => ({
      label: this.translate.instant(this.tabLabelKey(card.tab)),
      value: this.countText(card.tab),
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Empty-table message of the open tab. */
  get emptyKey(): string {
    return RECON_EMPTY_KEYS[this.tab];
  }

  /** Whether the server has more queue rows beyond the current page. */
  get queueHasMore(): boolean {
    return this.queuePage * this.queuePageSize < this.queueTotal;
  }

  /** Rows the tab last returned (queue: the server total), or null until the tab has been loaded. */
  tabCount(tab: ReconciliationTab): number | null {
    if (!this.loadedTabs.has(tab)) return null;
    if (tab === 'pending') return this.pending.length;
    if (tab === 'queue') return this.queueTotal;
    return this.unverified.length;
  }

  /** Count text for a stat card or tab badge. */
  countText(tab: ReconciliationTab): string {
    const n = this.tabCount(tab);
    return n === null ? RECON_COUNT_UNKNOWN : String(n);
  }

  /** Rows shown in the open tab's table (after the manual-review filter on the queue). */
  get shownCount(): number {
    if (this.tab === 'pending') return this.pending.length;
    if (this.tab === 'queue') return this.queueRows.length;
    return this.unverified.length;
  }

  get intervalLabelSeconds(): number {
    return intervalSeconds(this.status?.checkIntervalMs ?? 0);
  }

  ngOnInit(): void {
    this.refreshAll();
    this.syncPolling();
  }

  ngOnDestroy(): void {
    this.stopPolling();
    this.destroy$.next();
    this.destroy$.complete();
  }

  selectTab(tab: ReconciliationTab): void {
    if (tab === this.tab) return;
    this.tab = tab;
    this.loadTab();
  }

  refreshAll(): void {
    this.loadStatus();
    this.loadTab();
  }

  setAutoRefresh(on: boolean): void {
    this.autoRefresh = on;
    this.syncPolling();
  }

  loadStatus(): void {
    this.service
      .status()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (s) => {
          this.status = s;
          this.statusError = '';
        },
        error: (e: unknown) => {
          this.statusError = this.errors.messageFor(e, 'adminTrainRecon.errors.status');
        },
      });
  }

  loadTab(): void {
    this.loading = true;
    this.loadError = '';
    const fail = (e: unknown): void => {
      this.loading = false;
      this.loadError = this.errors.messageFor(e, 'adminTrainRecon.loadError');
    };
    const loadedTab = this.tab;
    const done = (): void => {
      this.loadedTabs.add(loadedTab);
      this.loading = false;
      this.lastUpdated = new Date();
    };
    if (this.tab === 'pending') {
      this.service.pending().pipe(takeUntil(this.destroy$)).subscribe({
        next: (rows) => {
          this.pending = rows;
          done();
        },
        error: fail,
      });
    } else if (this.tab === 'queue') {
      this.service.queue(this.queueStatus, this.queuePage, this.queuePageSize).pipe(takeUntil(this.destroy$)).subscribe({
        next: (page) => {
          this.queue = page.items;
          this.queueTotal = page.total;
          done();
        },
        error: fail,
      });
    } else {
      this.service.unverified().pipe(takeUntil(this.destroy$)).subscribe({
        next: (rows) => {
          this.unverified = rows;
          done();
        },
        error: fail,
      });
    }
  }

  queueFilterChanged(): void {
    this.queuePage = 1;
    this.loadTab();
  }

  changeQueuePage(page: number): void {
    this.queuePage = page;
    this.loadTab();
  }

  changeQueuePageSize(size: number): void {
    this.queuePageSize = size;
    this.queuePage = 1;
    this.loadTab();
  }

  retry(bookingId: number): void {
    if (this.retryingId !== null) return;
    this.retryingId = bookingId;
    this.service
      .retry(bookingId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (outcome) => {
          this.retryingId = null;
          this.lastOutcome = outcome;
          const result = this.outcomeLabel(outcome.result);
          this.notifier.info(this.translate.instant('adminTrainRecon.toast.retried', { result, notes: outcome.notes ?? '' }));
          this.loadTab();
        },
        error: (e: unknown) => {
          this.retryingId = null;
          this.errors.notify(e, 'adminTrainRecon.errors.retry');
        },
      });
  }

  /** Opens the inline pause/resume confirmation (the flag is per instance and lost on restart). */
  toggleJob(): void {
    if (!this.status || this.toggling) return;
    this.confirmingToggle = true;
  }

  /** Pauses or resumes after the inline confirmation. */
  confirmToggle(): void {
    const s = this.status;
    if (!s || this.toggling) return;
    const pause = !s.paused;
    this.toggling = true;
    const call = pause ? this.service.stop() : this.service.start();
    call.pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.toggling = false;
        this.confirmingToggle = false;
        this.notifier.success(this.translate.instant(pause ? 'adminTrainRecon.toast.paused' : 'adminTrainRecon.toast.resumed'));
        this.loadStatus();
      },
      error: (e: unknown) => {
        this.toggling = false;
        this.errors.notify(e, 'adminTrainRecon.errors.toggle');
      },
    });
  }

  outcomeLabel(code: string): string {
    return this.labelOf(OUTCOME_LABEL_KEYS, code);
  }

  outcomeTone(code: string): StatusTone {
    return statusTone(OUTCOME_TONES, code);
  }

  reconLabel(code: string | null): string {
    return this.labelOf(RECON_STATUS_LABEL_KEYS, code);
  }

  reconTone(code: string | null): StatusTone {
    return statusTone(RECON_STATUS_TONES, code);
  }

  irctcTone(code: string | null): StatusTone {
    return statusTone(IRCTC_STATUS_TONES, code);
  }

  tabLabelKey(tab: ReconciliationTab): string {
    return `adminTrainRecon.tabs.${tab}`;
  }

  money(value: RouAmountLike): string {
    return formatTrainMoney(value);
  }

  private syncPolling(): void {
    this.stopPolling();
    if (!this.autoRefresh) return;
    this.pollSub = timer(RECONCILIATION_REFRESH_MS, RECONCILIATION_REFRESH_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.refreshAll());
  }

  private stopPolling(): void {
    this.pollSub?.unsubscribe();
    this.pollSub = null;
  }

  private labelOf(map: Readonly<Record<string, string>>, code: string | null): string {
    if (!code) return '';
    const key = map[code];
    return key ? this.translate.instant(key) : code;
  }

  /** "PNR · booking id" (or "— · id" when the PNR is not yet known). */
  private bookingCell(pnr: string | null, bookingId: number): string {
    return `${pnr || this.translate.instant('adminShared.fields.none')}${RECON_CELL_SEPARATOR}${bookingId}`;
  }

  private dateCell(value: string | null, pattern: string): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, pattern, this.locale) || value;
    } catch {
      return value;
    }
  }

  private buildColumns<T extends object>(
    defs: readonly ReconColumnDef[],
    renders: Partial<Record<string, (row: T) => string>>,
  ): RouCommonTableColumn<T>[] {
    return defs.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }
}
