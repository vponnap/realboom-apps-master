import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem } from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import {
  STATUS_TABS,
  TRAIN_BOOKINGS_NO_VALUE,
  TRAIN_BOOKINGS_PAGE_SIZE_OPTIONS,
  TRAIN_BOOKINGS_STAT_CARDS,
  TRAIN_BOOKINGS_TABLE_COLUMNS,
  TRAIN_BOOKING_STATUS_CONFIRMED,
  TRAIN_BOOKING_STATUS_PAYMENT_FAILED,
  TRAIN_BOOKING_STATUS_PAYMENT_PENDING,
  TrainBookingsStatField,
} from './train-bookings.constants';

interface TrainPassenger {
  name?: string;
  age?: number;
  gender?: string;
  mobile?: string;
  email?: string;
}

interface TrainBookingRecord {
  clientTransactionId?: string;
  userId?: string;
  trainNo?: string;
  trainName?: string;
  journeyDate?: string;
  fromStn?: string;
  toStn?: string;
  jClass?: string;
  jClassName?: string;
  localPaymentStatus?: string;
  irctcBookingStatus?: string;
  pnrNumber?: string;
  ticketFare?: string;
  totalFare?: string;
  passengers?: TrainPassenger[];
  payment?: { status?: string; amount?: string; razorpayOrderId?: string; razorpayPaymentId?: string };
}

interface TrainBookingsResponse {
  status?: boolean;
  object?: { bookings?: TrainBookingRecord[] };
  bookings?: TrainBookingRecord[];
}

@Component({
  selector: 'app-train-bookings',
  templateUrl: './train-bookings.html',
  styleUrls: ['./train-bookings.scss'],
  standalone: false,
})
export class TrainBookings implements OnInit {
  bookings: TrainBookingRecord[] = [];
  filtered: TrainBookingRecord[] = [];
  isLoading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  search = '';
  status = 'ALL';
  page = 1;
  limit = 20;
  columns: RouCommonTableColumn<TrainBookingRecord>[] = [];

  readonly statusTabs = STATUS_TABS;
  readonly pageSizeOptions = TRAIN_BOOKINGS_PAGE_SIZE_OPTIONS;
  private readonly baseUrl = environment.bookingApiUrl.replace(/\/booking\/?$/, '');

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.filtered.length / this.limit));
  }

  get paginatedFiltered(): TrainBookingRecord[] {
    const start = (this.page - 1) * this.limit;
    return this.filtered.slice(start, start + this.limit);
  }

  get confirmedCount(): number {
    return this.countOfStatus(TRAIN_BOOKING_STATUS_CONFIRMED);
  }
  get pendingCount(): number {
    return this.countOfStatus(TRAIN_BOOKING_STATUS_PAYMENT_PENDING);
  }
  get failedCount(): number {
    return this.countOfStatus(TRAIN_BOOKING_STATUS_PAYMENT_FAILED);
  }
  get totalRevenue(): string {
    const sum = this.bookings
      .filter(b => this.bookingStatus(b) === TRAIN_BOOKING_STATUS_CONFIRMED)
      .reduce((s, b) => s + parseFloat(b.totalFare || b.payment?.amount || '0'), 0);
    return `₹${sum.toFixed(2)}`;
  }

  /** Headline tiles above the table. */
  get statCards(): RouStatCardItem[] {
    const values: Record<TrainBookingsStatField, number | string> = {
      total: this.bookings.length,
      confirmed: `${this.confirmedCount} / ${this.bookings.length}`,
      pending: this.pendingCount,
      revenue: this.totalRevenue,
    };
    return TRAIN_BOOKINGS_STAT_CARDS.map(card => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  constructor(
    private http: HttpClient,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.loadBookings();
  }

  /** Column headings and the plain-text cell renderers of the booking table. */
  private buildColumns(): RouCommonTableColumn<TrainBookingRecord>[] {
    const none = TRAIN_BOOKINGS_NO_VALUE;
    const renderers: Record<string, (b: TrainBookingRecord) => string> = {
      userId: b => {
        const p = this.passenger(b);
        return `${p.name || b.userId || none} · ${p.mobile || p.email || b.userId || none}`;
      },
      trainNo: b => `${b.trainNo || none} · ${b.trainName || none} (${b.jClassName || b.jClass || none})`,
      journeyDate: b => `${b.fromStn || none} → ${b.toStn || none} · ${b.journeyDate || none}`,
      pnrNumber: b => b.pnrNumber || none,
      irctcBookingStatus: b => `${this.paymentStatus(b)} · ${b.irctcBookingStatus || none}`,
      totalFare: b => `₹ ${this.totalAmount(b)}`,
      clientTransactionId: b => b.clientTransactionId || none,
    };
    return TRAIN_BOOKINGS_TABLE_COLUMNS.map(col => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  loadBookings(): void {
    this.isLoading = true;
    this.hasError = false;
    this.http.get<TrainBookingsResponse>(`${this.baseUrl}/irctc/booking/admin/bookings`)
      .pipe(finalize(() => { this.isLoading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (res) => {
          this.bookings = res.object?.bookings ?? res.bookings ?? [];
          this.lastUpdated = new Date();
          this.applyFilters();
          this.cdr.detectChanges();
        },
        error: () => {
          this.hasError = true;
          this.bookings = [];
          this.filtered = [];
          this.cdr.detectChanges();
        },
      });
  }

  applyFilters(): void {
    const q = this.search.trim().toLowerCase();
    this.filtered = this.bookings.filter((b) => {
      const statusOk = this.status === 'ALL' || this.bookingStatus(b) === this.status;
      const passenger = this.passenger(b);
      const haystack = [b.clientTransactionId, b.userId, b.pnrNumber, b.trainNo, b.trainName, b.fromStn, b.toStn, passenger.name, passenger.mobile, passenger.email]
        .filter(Boolean).join(' ').toLowerCase();
      return statusOk && (!q || haystack.includes(q));
    });
    this.page = 1;
  }

  clearFilters(): void {
    this.search = '';
    this.status = 'ALL';
    this.applyFilters();
  }

  setStatus(s: string): void {
    this.status = s;
    this.applyFilters();
  }

  /** Footer page change (1-based). */
  onPage(page: number): void {
    if (page >= 1 && page <= this.totalPages) this.page = page;
  }

  onPageSize(size: number): void {
    this.limit = size;
    this.page = 1;
  }

  passenger(b: TrainBookingRecord): TrainPassenger {
    return b.passengers?.[0] ?? {};
  }

  paymentStatus(b: TrainBookingRecord): string {
    return b.payment?.status || b.localPaymentStatus || TRAIN_BOOKINGS_NO_VALUE;
  }

  totalAmount(b: TrainBookingRecord): string {
    return b.totalFare || b.payment?.amount || '0.00';
  }

  private bookingStatus(b: TrainBookingRecord): string {
    return (b.irctcBookingStatus ?? '').toUpperCase();
  }

  private countOfStatus(status: string): number {
    return this.bookings.filter(b => this.bookingStatus(b) === status).length;
  }
}
