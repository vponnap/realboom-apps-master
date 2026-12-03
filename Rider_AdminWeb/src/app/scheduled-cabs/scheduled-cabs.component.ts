import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import {
  RIDE_FILTERS,
  SCHEDULED_CABS_DROP_PREVIEW_LENGTH,
  SCHEDULED_CABS_NO_VALUE,
  SCHEDULED_CABS_PAGE_SIZE_OPTIONS,
  SCHEDULED_CABS_STAT_CARDS,
  SCHEDULED_CABS_TABLE_COLUMNS,
  SCHEDULED_CABS_USER_ID_PREVIEW_LENGTH,
  ScheduledCabsStatField,
} from './scheduled-cabs.constants';

interface ScheduledCab {
  id: string;
  userId: string;
  pnrNumber: string;
  trainNumber: string;
  arrivalStation: string;
  dropLocation: string;
  vehicleType: string;
  paymentMethod: string;
  scheduledAt: string;
  status: string;
  createdAt: string;
  user?: { id: string; name: string; phone: string; email: string };
}

@Component({
  selector: 'app-scheduled-cabs',
  templateUrl: './scheduled-cabs.component.html',
  styleUrls: ['./scheduled-cabs.component.scss'],
  standalone: false,
})
export class ScheduledCabsComponent implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  rides: ScheduledCab[] = [];
  loading = false;
  error = '';
  lastUpdated: Date | null = null;

  cancellingId: string | null = null;
  cancelConfirmRide: ScheduledCab | null = null;
  cancelReason = '';

  searchQuery = '';
  rideFilter = 'all';

  page = 1;
  limit = 20;

  readonly pageSizeOptions = SCHEDULED_CABS_PAGE_SIZE_OPTIONS;
  readonly rideFilters = RIDE_FILTERS;
  columns: RouCommonTableColumn<ScheduledCab>[] = [];

  constructor(
    private http: HttpClient,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.load();
  }

  /** Column headings and the plain-text cell renderers of the scheduled cabs table. */
  private buildColumns(): RouCommonTableColumn<ScheduledCab>[] {
    const renderers: Record<string, (ride: ScheduledCab) => string> = {
      scheduledAt: ride => `${this.formatDate(ride.scheduledAt)} · ${this.statusLabel(ride)}`,
      pnrNumber: ride => `${ride.pnrNumber || SCHEDULED_CABS_NO_VALUE} · ${this.translate.instant('scheduledCabs.train')} ${ride.trainNumber || SCHEDULED_CABS_NO_VALUE}`,
      arrivalStation: ride => this.stationLabel(ride),
      'user.name': ride => this.customerLabel(ride),
      vehicleType: ride => ride.vehicleType || SCHEDULED_CABS_NO_VALUE,
      paymentMethod: ride => ride.paymentMethod || SCHEDULED_CABS_NO_VALUE,
      createdAt: ride => this.formatDate(ride.createdAt),
    };
    return SCHEDULED_CABS_TABLE_COLUMNS.map(col => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private statusLabel(ride: ScheduledCab): string {
    return this.translate.instant(this.isOverdue(ride) ? 'scheduledCabs.statusChip.overdue' : 'scheduledCabs.statusChip.scheduled');
  }

  private stationLabel(ride: ScheduledCab): string {
    const station = ride.arrivalStation || SCHEDULED_CABS_NO_VALUE;
    const drop = (ride.dropLocation || '').slice(0, SCHEDULED_CABS_DROP_PREVIEW_LENGTH);
    return drop ? `${station} · ${drop}` : station;
  }

  private customerLabel(ride: ScheduledCab): string {
    if (ride.user) return ride.user.phone ? `${ride.user.name} · ${ride.user.phone}` : ride.user.name;
    return `${(ride.userId || '').slice(0, SCHEDULED_CABS_USER_ID_PREVIEW_LENGTH)}…`;
  }

  /** Headline tiles above the table. */
  get statCards(): RouStatCardItem[] {
    const values: Record<ScheduledCabsStatField, number> = {
      total: this.rides.length,
      today: this.todayCount,
      upcoming: this.upcomingCount,
      overdue: this.overdueCount,
    };
    return SCHEDULED_CABS_STAT_CARDS.map(card => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Text of the table's "no rows" line, depending on the active search and filter. */
  get emptyMessage(): string {
    if (this.searchQuery) return this.translate.instant('scheduledCabs.emptyState.noResults', { query: this.searchQuery });
    if (this.rideFilter !== 'all') return this.translate.instant('scheduledCabs.emptyState.noFilterMatch');
    return this.translate.instant('scheduledCabs.emptyState.hint');
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.http
      .get<any>(`${environment.apiUrl}/admin/rides`, {
        params: { status: 'SCHEDULED', page: '0', size: '1000' },
      })
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (res) => {
          const data = res.data ?? res;
          this.rides = data.content ?? [];
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: (err) => {
          this.error = err?.error?.message ?? this.translate.instant('scheduledCabs.messages.loadFailed');
          this.cdr.detectChanges();
        },
      });
  }

  // ── Stats ──────────────────────────────────────────────────────────────────
  get todayCount(): number {
    const t = new Date().toDateString();
    return this.rides.filter(r => new Date(r.scheduledAt).toDateString() === t).length;
  }

  get upcomingCount(): number {
    const now = new Date();
    return this.rides.filter(r => new Date(r.scheduledAt) > now).length;
  }

  get overdueCount(): number {
    const now = new Date();
    return this.rides.filter(r => new Date(r.scheduledAt) < now).length;
  }

  // ── Client-side filter ────────────────────────────────────────────────────
  get filteredRides(): ScheduledCab[] {
    const q = this.searchQuery.trim().toLowerCase();
    const now = new Date();
    const todayStr = now.toDateString();

    return this.rides.filter(ride => {
      const matchSearch = !q ||
        (ride.pnrNumber || '').toLowerCase().includes(q) ||
        (ride.trainNumber || '').toLowerCase().includes(q) ||
        (ride.arrivalStation || '').toLowerCase().includes(q) ||
        (ride.dropLocation || '').toLowerCase().includes(q) ||
        (ride.user?.name || '').toLowerCase().includes(q) ||
        (ride.user?.phone || '').toLowerCase().includes(q);

      const d = new Date(ride.scheduledAt);
      const matchFilter =
        this.rideFilter === 'all' ||
        (this.rideFilter === 'today'    && d.toDateString() === todayStr) ||
        (this.rideFilter === 'upcoming' && d > now) ||
        (this.rideFilter === 'overdue'  && d < now);

      return matchSearch && matchFilter;
    });
  }

  // ── Pagination ─────────────────────────────────────────────────────────────
  get totalPages(): number {
    return Math.max(1, Math.ceil(this.filteredRides.length / this.limit));
  }

  get paginatedRides(): ScheduledCab[] {
    const s = (this.page - 1) * this.limit;
    return this.filteredRides.slice(s, s + this.limit);
  }

  // ── Controls ───────────────────────────────────────────────────────────────
  setFilter(value: string): void { this.rideFilter = value; this.page = 1; }
  onSearchChange(): void { this.page = 1; }
  /** Footer page change (1-based). */
  onPage(page: number): void { if (page >= 1 && page <= this.totalPages) this.page = page; }
  onPageSize(size: number): void { this.limit = size; this.page = 1; }

  isOverdue(ride: ScheduledCab): boolean {
    return new Date(ride.scheduledAt) < new Date();
  }

  // ── Cancel ─────────────────────────────────────────────────────────────────
  openCancelConfirm(ride: ScheduledCab): void {
    this.cancelConfirmRide = ride;
    this.cancelReason = '';
    this.cdr.detectChanges();
  }

  closeCancel(): void {
    this.cancelConfirmRide = null;
    this.cdr.detectChanges();
  }

  confirmCancel(): void {
    if (!this.cancelConfirmRide) return;
    const rideId = this.cancelConfirmRide.id;
    this.cancellingId = rideId;
    this.cancelConfirmRide = null;
    this.cdr.detectChanges();

    this.http
      .post<any>(`${environment.apiUrl}/admin/rides/${rideId}/cancel`, {
        reason: this.cancelReason || 'Admin cancellation',
      })
      .subscribe({
        next: () => { this.cancellingId = null; this.load(); },
        error: () => { this.cancellingId = null; this.cdr.detectChanges(); },
      });
  }

  // ── Helpers ────────────────────────────────────────────────────────────────
  formatDate(iso: string | null): string {
    if (!iso) return SCHEDULED_CABS_NO_VALUE;
    try {
      return this.rouTimezone.formatLocale(iso, 'datetime', {
        day: '2-digit', month: 'short', year: 'numeric',
        hour: '2-digit', minute: '2-digit',
      }, 'en-IN');
    } catch { return iso; }
  }
}
