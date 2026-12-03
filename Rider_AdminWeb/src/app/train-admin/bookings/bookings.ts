import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, distinctUntilChanged, takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { BookingFilter, BookingStatusCounts, BookingTab, TrainBooking } from './bookings.models';
import { TrainBookingsService, formatTrainMoney } from './bookings.service';
import {
  BOOKING_CLASS_OPTIONS,
  BOOKING_DEFAULT_PAGE_SIZE,
  BOOKING_JOURNEY_DATE_FORMAT,
  BOOKING_PAGE_SIZES,
  BOOKING_PAYMENT_STATUS_OPTIONS,
  BOOKING_STAT_CARDS,
  BOOKING_STATUS_COLUMN,
  BOOKING_STATUS_LABEL_KEYS,
  BOOKING_TABLE_COLUMNS,
  BOOKING_TABS,
  EMPTY_BOOKING_FILTER,
  EMPTY_STATUS_COUNTS,
  PAYMENT_STATUS_LABEL_KEYS,
  SEARCH_DEBOUNCE_MS,
  SEARCH_MAX_LENGTH,
} from './bookings.constants';

/** Train bookings list: status tabs with counts, filters, pager, in-page detail view and CSV export. */
@Component({
  selector: 'app-train-admin-bookings',
  standalone: false,
  templateUrl: './bookings.html',
  styleUrl: './bookings.scss',
})
export class TrainAdminBookings implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainBookingsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<string>();
  private loadSeq = 0;
  private scrollY = 0;
  private returnFocusTo: HTMLElement | null = null;
  /** Columns without / with the status column (the latter only on the "All" tab). */
  private baseColumns: RouCommonTableColumn<TrainBooking>[] = [];
  private allColumns: RouCommonTableColumn<TrainBooking>[] = [];

  readonly tabs = BOOKING_TABS;
  readonly pageSizes: number[] = [...BOOKING_PAGE_SIZES];
  readonly classOptions = BOOKING_CLASS_OPTIONS;
  readonly paymentOptions = BOOKING_PAYMENT_STATUS_OPTIONS;
  readonly searchMax = SEARCH_MAX_LENGTH;
  statCards: RouStatCardItem[] = [];

  filter: BookingFilter = { ...EMPTY_BOOKING_FILTER };
  counts: BookingStatusCounts = { ...EMPTY_STATUS_COUNTS };
  rows: TrainBooking[] = [];
  page = 1;
  pageSize = BOOKING_DEFAULT_PAGE_SIZE;
  total = 0;
  loading = false;
  loadError = '';
  exporting = false;
  lastUpdated: Date | null = null;
  selected: TrainBooking | null = null;

  ngOnInit(): void {
    this.buildColumns();
    this.statCards = this.buildStatCards();
    this.search$
      .pipe(debounceTime(SEARCH_DEBOUNCE_MS), distinctUntilChanged(), takeUntil(this.destroy$))
      .subscribe((q) => {
        this.filter = { ...this.filter, query: q };
        this.reloadFromFirst();
      });
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get dateRangeInvalid(): boolean {
    return !!this.filter.fromDate && !!this.filter.toDate && this.filter.toDate < this.filter.fromDate;
  }

  get showStatusColumn(): boolean {
    return this.filter.status === 'All';
  }

  get columns(): RouCommonTableColumn<TrainBooking>[] {
    return this.showStatusColumn ? this.allColumns : this.baseColumns;
  }

  get hasActiveFilters(): boolean {
    const f = this.filter;
    return !!(f.query || f.fromDate || f.toDate || f.travelClass || f.paymentStatus);
  }

  onSearch(value: string): void {
    this.search$.next(value.trim());
  }

  selectTab(tab: BookingTab): void {
    if (tab === this.filter.status) return;
    this.filter = { ...this.filter, status: tab };
    this.reloadFromFirst();
  }

  /** Applies a changed select/date filter (a reversed date range is held back until fixed). */
  filtersChanged(): void {
    if (this.dateRangeInvalid) return;
    this.reloadFromFirst();
  }

  clearFilters(): void {
    this.filter = { ...EMPTY_BOOKING_FILTER, status: this.filter.status };
    this.reloadFromFirst();
  }

  changePage(page: number): void {
    this.page = page;
    this.load();
  }

  changePageSize(size: number): void {
    this.pageSize = size;
    this.reloadFromFirst();
  }

  reloadFromFirst(): void {
    this.page = 1;
    this.load();
  }

  load(): void {
    const seq = ++this.loadSeq;
    this.loading = true;
    this.loadError = '';
    this.service
      .list(this.page, this.pageSize, this.filter)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          if (seq !== this.loadSeq) return;
          this.rows = view.items;
          this.total = view.total;
          this.counts = view.statusCounts;
          this.statCards = this.buildStatCards();
          this.loading = false;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          if (seq !== this.loadSeq) return;
          this.loading = false;
          this.rows = [];
          this.total = 0;
          this.loadError = this.errors.messageFor(e, 'adminTrainBookings.loadError');
        },
      });
  }

  exportCsv(): void {
    if (this.exporting) return;
    this.exporting = true;
    this.service
      .exportCsv(this.filter)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (name) => {
          this.exporting = false;
          this.notifier.success(this.translate.instant('adminTrainBookings.toast.exported', { name }));
        },
        error: (e: unknown) => {
          this.exporting = false;
          this.errors.notify(e, 'adminTrainBookings.exportError');
        },
      });
  }

  open(row: TrainBooking): void {
    this.returnFocusTo = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.scrollY = window.scrollY;
    this.selected = row;
    window.scrollTo({ top: 0 });
  }

  /** Back to the list: filters, tab and page are untouched; scroll and focus return to the originating row. */
  closeDrawer(): void {
    this.selected = null;
    setTimeout(() => {
      window.scrollTo({ top: this.scrollY });
      this.returnFocusTo?.focus({ preventScroll: true });
    });
  }

  /** The drawer changed the booking (refund, sync, cancel...): refresh the list. */
  onChanged(): void {
    this.load();
  }

  onDetailRefreshed(row: TrainBooking): void {
    this.selected = row;
    this.rows = this.rows.map((r) => (r.id === row.id ? row : r));
  }

  statusLabel(code: string | null): string {
    return this.labelOf(BOOKING_STATUS_LABEL_KEYS, code);
  }

  paymentLabel(code: string | null): string {
    return this.labelOf(PAYMENT_STATUS_LABEL_KEYS, code);
  }

  tabLabel(tab: BookingTab): string {
    return this.translate.instant(BOOKING_STATUS_LABEL_KEYS[tab]);
  }

  private buildStatCards(): RouStatCardItem[] {
    return BOOKING_STAT_CARDS.map((c) => ({
      label: this.translate.instant(c.labelKey),
      value: this.counts[c.tab],
      icon: c.icon,
      tone: c.tone,
    }));
  }

  /** Column headings in the current language plus the plain-text cell renderers. */
  private buildColumns(): void {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const join = (parts: readonly (string | null | undefined)[]): string => parts.filter(Boolean).join(' ');
    const renderers: Readonly<Record<string, (row: TrainBooking) => string>> = {
      userName: (r) => [r.userName || none(), r.userPhone].filter(Boolean).join(' · '),
      route: (r) => `${r.from ?? ''} → ${r.to ?? ''}`,
      trainNumber: (r) => join([r.trainNumber, r.trainName]),
      journeyDate: (r) => (r.journeyDate ? this.rouTimezone.formatDateTime(r.journeyDate, BOOKING_JOURNEY_DATE_FORMAT, this.locale) : none()),
      travelClass: (r) =>
        [r.travelClass, r.distance ? this.translate.instant('adminTrainBookings.km', { distance: r.distance }) : '']
          .filter(Boolean)
          .join(' · '),
      pnr: (r) => `${r.pnr || none()} · ${r.id}`,
      amount: (r) => formatTrainMoney(r.amount, this.locale) || none(),
      paymentStatus: (r) => this.paymentLabel(r.paymentStatus),
      bookingStatus: (r) => this.statusLabel(r.bookingStatus),
    };
    const toColumn = (c: { key: string; labelKey: string }): RouCommonTableColumn<TrainBooking> => ({
      key: c.key,
      label: this.translate.instant(c.labelKey),
      render: renderers[c.key],
    });
    this.baseColumns = BOOKING_TABLE_COLUMNS.map(toColumn);
    this.allColumns = [...this.baseColumns, toColumn(BOOKING_STATUS_COLUMN)];
  }

  private labelOf(map: Readonly<Record<string, string>>, code: string | null): string {
    if (!code) return '';
    const key = map[code];
    return key ? this.translate.instant(key) : code;
  }
}
