import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS } from '../../shared/ui/ui.constants';
import {
  TDR_BOOKING_COLUMNS,
  TDR_BOOKING_STATUS_LABEL_KEYS,
  TDR_BOOKING_STATUS_TONES,
  TDR_DATE_TIME_FORMAT,
  TDR_FILING_COLUMNS,
  TDR_FILING_STATUSES,
  TDR_FILING_STATUS_LABEL_KEYS,
  TDR_FILING_STATUS_TONES,
  TDR_LIST_LIMIT,
  TDR_REFUND_STATUS_TONES,
} from './tdr.constants';
import { formatTrainMoney } from '../bookings/bookings.service';
import { TdrBooking, TdrFiling } from './tdr.models';
import { TrainTdrService } from './tdr.service';

@Component({
  selector: 'app-train-admin-tdr',
  standalone: false,
  templateUrl: './tdr.html',
  styleUrl: './tdr.scss',
})
export class TrainAdminTdr implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainTdrService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();
  private filingsRequest$ = new Subject<void>();

  readonly filingStatuses = TDR_FILING_STATUSES;
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly bookingColumns: RouCommonTableColumn<TdrBooking>[] = this.buildBookingColumns();
  readonly filingColumns: RouCommonTableColumn<TdrFiling>[] = this.buildFilingColumns();
  filings: TdrFiling[] = [];
  filingsLoading = true;
  filingsError = '';
  filingStatus = '';
  filingsPage = 1;
  filingsPageSize = DEFAULT_PAGE_SIZE;
  filingsTotal = 0;

  rows: TdrBooking[] = [];
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;

  get limitReached(): boolean {
    return this.rows.length >= TDR_LIST_LIMIT;
  }

  /** Whether the server has more filings beyond the current page. */
  get filingsHasMore(): boolean {
    return this.filingsPage * this.filingsPageSize < this.filingsTotal;
  }

  ngOnInit(): void {
    this.load();
    this.loadFilings();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
    this.filingsRequest$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .pending()
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (rows) => {
          this.loading = false;
          this.rows = rows;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainTdr.loadError');
        },
      });
  }

  loadFilings(): void {
    this.filingsLoading = true;
    this.filingsError = '';
    this.filingsRequest$.next();
    this.service
      .filings(this.filingsPage, this.filingsPageSize, this.filingStatus || undefined)
      .pipe(takeUntil(this.filingsRequest$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.filingsLoading = false;
          this.filings = view.items;
          this.filingsTotal = view.total;
        },
        error: (e: unknown) => {
          this.filingsLoading = false;
          this.filingsError = this.errors.messageFor(e, 'adminTrainTdr.filings.loadError');
        },
      });
  }

  onFilingStatus(status: string): void {
    this.filingStatus = status;
    this.filingsPage = 1;
    this.loadFilings();
  }

  onFilingsPage(page: number): void {
    this.filingsPage = page;
    this.loadFilings();
  }

  onFilingsPageSize(size: number): void {
    this.filingsPageSize = size;
    this.filingsPage = 1;
    this.loadFilings();
  }

  filingLabel(code: string | null): string {
    if (!code) return '';
    const key = TDR_FILING_STATUS_LABEL_KEYS[code];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  filingTone(code: string | null): StatusTone {
    return statusTone(TDR_FILING_STATUS_TONES, code);
  }

  statusLabel(code: string | null): string {
    if (!code) return '';
    const key = TDR_BOOKING_STATUS_LABEL_KEYS[code];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  bookingTone(code: string | null): StatusTone {
    return statusTone(TDR_BOOKING_STATUS_TONES, code);
  }

  refundTone(code: string | null): StatusTone {
    return statusTone(TDR_REFUND_STATUS_TONES, code?.toUpperCase());
  }

  user(row: TdrBooking): string {
    return row.userName || row.userPhone || '';
  }

  private buildBookingColumns(): RouCommonTableColumn<TdrBooking>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: TdrBooking) => string>> = {
      pnr: (row) => row.pnr || none(),
      userName: (row) => this.user(row) || none(),
      bookingDate: (row) => this.dateCell(row.bookingDate) || none(),
      amount: (row) => this.moneyCell(row.amount),
      bookingStatus: (row) => this.statusLabel(row.bookingStatus),
      refundStatus: (row) => row.refundStatus ?? '',
    };
    return TDR_BOOKING_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private buildFilingColumns(): RouCommonTableColumn<TdrFiling>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: TdrFiling) => string>> = {
      tdrReference: (row) => row.tdrReference || none(),
      clientTxnId: (row) => row.clientTxnId || String(row.bookingId),
      reasonIndex: (row) => row.reasonIndex || none(),
      remarks: (row) => row.remarks || none(),
      status: (row) => this.filingLabel(row.status),
      refundAmount: (row) => this.moneyCell(row.refundAmount) || none(),
      filedBy: (row) => row.filedBy || none(),
      createdAt: (row) => this.dateCell(row.createdAt) || none(),
    };
    return TDR_FILING_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private dateCell(value: string | null): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, TDR_DATE_TIME_FORMAT, this.locale) || value;
    } catch {
      return value;
    }
  }

  private moneyCell(value: RouAmount | null): string {
    return formatTrainMoney(value, this.locale);
  }
}
