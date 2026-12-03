import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem } from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import {
  QUEUE_FILTERS,
  STATION_QUEUE_NO_VALUE,
  STATION_QUEUE_PAGE_SIZE_OPTIONS,
  STATION_QUEUE_STAT_CARDS,
  STATION_QUEUE_TABLE_COLUMNS,
  StationQueueStatField,
} from './station-queue.constants';

interface QueueEntry {
  driverId: string;
  vehicleType: string;
  joinedAt: string;
}

interface StationQueue {
  stationCode: string;
  stationName: string;
  stationLat: number;
  stationLng: number;
  entries: QueueEntry[];
}

interface StationForm {
  stationCode: string;
  stationName: string;
  stationLat: number | null;
  stationLng: number | null;
}

interface FlatEntry {
  stationCode: string;
  stationName: string;
  position: number;
  driverId: string;
  vehicleType: string;
  joinedAt: string;
  stationRef: StationQueue;
}

@Component({
  selector: 'app-station-queue',
  templateUrl: './station-queue.component.html',
  styleUrls: ['./station-queue.component.scss'],
  standalone: false,
})
export class StationQueueComponent implements OnInit {
  stations: StationQueue[] = [];
  loading = false;
  error = '';
  removingDriverId: string | null = null;
  lastUpdated: Date | null = null;
  confirmClearStation: StationQueue | null = null;
  searchQuery = '';
  queueFilter = 'all';

  // ── Station create / edit dialog ──────────────────────────────────────────
  showStationDialog = false;
  editingStation: StationQueue | null = null;
  stationSubmitting = false;
  stationError = '';
  stationForm: StationForm = { stationCode: '', stationName: '', stationLat: null, stationLng: null };
  page = 1;
  limit = 20;

  readonly pageSizeOptions = STATION_QUEUE_PAGE_SIZE_OPTIONS;
  readonly queueFilters = QUEUE_FILTERS;
  columns: RouCommonTableColumn<FlatEntry>[] = [];
  private readonly stationBaseUrl = environment.bookingApiUrl.replace(/\/booking\/?$/, '');

  constructor(
    private http: HttpClient,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.loadStations();
  }

  /** Column headings and the plain-text cell renderers of the queue table. */
  private buildColumns(): RouCommonTableColumn<FlatEntry>[] {
    const renderers: Record<string, (row: FlatEntry) => string> = {
      stationName: row => `${row.stationName} · ${row.stationCode}`,
      position: row => this.positionLabel(row),
      driverId: row => row.driverId || this.translate.instant('stationQueue.emptyQueue'),
      vehicleType: row => row.vehicleType || STATION_QUEUE_NO_VALUE,
      joinedAt: row => this.getWaitTime(row.joinedAt),
    };
    return STATION_QUEUE_TABLE_COLUMNS.map(col => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  /** Queue position; the head of the queue is marked as next, an empty-station placeholder row shows a dash. */
  private positionLabel(row: FlatEntry): string {
    if (row.position === 0) return STATION_QUEUE_NO_VALUE;
    return row.position === 1 ? `1 · ${this.translate.instant('stationQueue.next')}` : String(row.position);
  }

  /** Headline tiles above the table. */
  get statCards(): RouStatCardItem[] {
    const values: Record<StationQueueStatField, number | string> = {
      totalDrivers: this.totalDrivers,
      activeStations: `${this.activeQueues} / ${this.stations.length}`,
      totalStations: this.stations.length,
      queueEntries: this.flatEntries.length,
    };
    return STATION_QUEUE_STAT_CARDS.map(card => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Text of the table's "no rows" line, depending on whether a search is active. */
  get emptyMessage(): string {
    return this.searchQuery
      ? this.translate.instant('stationQueue.emptyState.noResults', { query: this.searchQuery })
      : this.translate.instant('stationQueue.emptyState.hint');
  }

  // ── Flat entry list (all drivers from all filtered stations) ──────────────
  get flatEntries(): FlatEntry[] {
    const q = this.searchQuery.trim().toLowerCase();

    const stations = this.stations.filter((s) => {
      const matchSearch = !q ||
        s.stationName.toLowerCase().includes(q) ||
        s.stationCode.toLowerCase().includes(q);
      const matchFilter =
        this.queueFilter === 'all' ||
        (this.queueFilter === 'active' && s.entries.length > 0) ||
        (this.queueFilter === 'empty'  && s.entries.length === 0);
      return matchSearch && matchFilter;
    });

    const result: FlatEntry[] = [];
    for (const station of stations) {
      station.entries.forEach((entry, i) => {
        result.push({
          stationCode: station.stationCode,
          stationName: station.stationName,
          position: i + 1,
          driverId: entry.driverId,
          vehicleType: entry.vehicleType,
          joinedAt: entry.joinedAt,
          stationRef: station,
        });
      });
      // If filter is 'empty', show a placeholder row so empty stations appear
      if (this.queueFilter === 'empty' || (this.queueFilter === 'all' && station.entries.length === 0)) {
        if (station.entries.length === 0) {
          result.push({
            stationCode: station.stationCode,
            stationName: station.stationName,
            position: 0,
            driverId: '',
            vehicleType: '',
            joinedAt: '',
            stationRef: station,
          });
        }
      }
    }
    return result;
  }

  // ── Pagination ─────────────────────────────────────────────────────────────
  get totalPages(): number {
    return Math.max(1, Math.ceil(this.flatEntries.length / this.limit));
  }

  get paginatedEntries(): FlatEntry[] {
    const start = (this.page - 1) * this.limit;
    return this.flatEntries.slice(start, start + this.limit);
  }

  // ── Stats ──────────────────────────────────────────────────────────────────
  get totalDrivers(): number {
    return this.stations.reduce((sum, s) => sum + s.entries.length, 0);
  }

  get activeQueues(): number {
    return this.stations.filter((s) => s.entries.length > 0).length;
  }

  // ── Actions ────────────────────────────────────────────────────────────────
  setQueueFilter(value: string): void {
    this.queueFilter = value;
    this.page = 1;
  }

  onSearchChange(): void {
    this.page = 1;
  }

  /** Footer page change (1-based). */
  onPage(page: number): void {
    if (page >= 1 && page <= this.totalPages) this.page = page;
  }

  onPageSize(size: number): void {
    this.limit = size;
    this.page = 1;
  }

  loadStations(): void {
    this.loading = true;
    this.error = '';
    this.http.get<any>(`${this.stationBaseUrl}/station/list`)
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (res) => {
          const raw = Array.isArray(res) ? res
            : (res?.data ?? res?.stations ?? res?.object?.stations ?? res?.object ?? []);
          this.stations = (Array.isArray(raw) ? raw : []).map((s: any) => ({
            ...s,
            entries: Array.isArray(s.entries) ? s.entries : [],
          }));
          this.lastUpdated = new Date();
          this.cdr.detectChanges();
        },
        error: (err) => {
          this.error = err?.error?.message || err?.message || this.translate.instant('stationQueue.messages.loadFailed');
          this.cdr.detectChanges();
        },
      });
  }

  refreshQueue(): void {
    this.loadStations();
  }

  removeDriver(stationCode: string, driverId: string): void {
    this.removingDriverId = driverId;
    const params = new HttpParams().set('driverId', driverId);
    this.http.delete(`${this.stationBaseUrl}/station/${stationCode}/queue/leave`, { params }).subscribe({
      next: () => {
        this.removingDriverId = null;
        this.loadStations();
      },
      error: (err) => {
        this.removingDriverId = null;
        this.error = err?.error?.message || err?.message || this.translate.instant('stationQueue.messages.removeDriverFailed', { driverId });
      },
    });
  }

  requestClearStation(station: StationQueue): void {
    if (!station.entries.length) return;
    this.confirmClearStation = station;
  }

  cancelClear(): void {
    this.confirmClearStation = null;
  }

  confirmClear(): void {
    if (!this.confirmClearStation) return;
    const station = this.confirmClearStation;
    this.confirmClearStation = null;
    [...station.entries].forEach((entry) => {
      const params = new HttpParams().set('driverId', entry.driverId);
      this.http.delete(`${this.stationBaseUrl}/station/${station.stationCode}/queue/leave`, { params }).subscribe();
    });
    setTimeout(() => this.loadStations(), 700);
  }

  getWaitTime(joinedAt: string): string {
    if (!joinedAt) return STATION_QUEUE_NO_VALUE;
    const diff = Date.now() - new Date(joinedAt).getTime();
    const mins = Math.floor(diff / 60000);
    if (mins < 1) return this.translate.instant('stationQueue.justNow');
    if (mins < 60) return this.translate.instant('stationQueue.minsAgo', { mins });
    const hrs = Math.floor(mins / 60);
    const rem = mins % 60;
    return rem > 0
      ? this.translate.instant('stationQueue.hoursMinsAgo', { h: hrs, m: rem })
      : this.translate.instant('stationQueue.hoursAgo', { h: hrs });
  }

  /** HTML-escaped copy of a value, safe to interpolate into translated markup bound via [innerHTML]. */
  escapeHtml(value: string): string {
    return String(value ?? '').replace(/[&<>"']/g, (c) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] as string));
  }

  // ── Station dialog ────────────────────────────────────────────────────────
  openCreateDialog(): void {
    this.editingStation = null;
    this.stationForm = { stationCode: '', stationName: '', stationLat: null, stationLng: null };
    this.stationError = '';
    this.showStationDialog = true;
    this.cdr.detectChanges();
  }

  openEditDialog(station: StationQueue): void {
    this.editingStation = station;
    this.stationForm = {
      stationCode: station.stationCode,
      stationName: station.stationName,
      stationLat: station.stationLat ?? null,
      stationLng: station.stationLng ?? null,
    };
    this.stationError = '';
    this.showStationDialog = true;
    this.cdr.detectChanges();
  }

  closeStationDialog(): void {
    this.showStationDialog = false;
    this.editingStation = null;
    this.stationError = '';
    this.cdr.detectChanges();
  }

  submitStation(): void {
    const { stationCode, stationName, stationLat, stationLng } = this.stationForm;
    if (!stationCode.trim() || !stationName.trim()) {
      this.stationError = this.translate.instant('stationQueue.stationModal.errors.required');
      return;
    }
    if (stationLat === null || stationLng === null) {
      this.stationError = this.translate.instant('stationQueue.stationModal.errors.latLngRequired');
      return;
    }
    this.stationSubmitting = true;
    this.stationError = '';

    const body = { stationCode: stationCode.trim().toUpperCase(), stationName: stationName.trim(), stationLat, stationLng };
    const request$ = this.editingStation
      ? this.http.put<any>(`${this.stationBaseUrl}/station/${this.editingStation.stationCode}`, body)
      : this.http.post<any>(`${this.stationBaseUrl}/station`, body);

    request$.pipe(finalize(() => { this.stationSubmitting = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: () => { this.closeStationDialog(); this.loadStations(); },
        error: (err) => { this.stationError = err?.error?.errorMsg ?? err?.error?.message ?? this.translate.instant('stationQueue.stationModal.errors.saveFailed'); },
      });
  }

  deactivateStation(station: StationQueue): void {
    if (!confirm(this.translate.instant('stationQueue.messages.deactivateConfirm', { name: station.stationName, code: station.stationCode }))) return;
    this.http.delete(`${this.stationBaseUrl}/station/${station.stationCode}`).subscribe({
      next: () => this.loadStations(),
      error: (err) => { this.error = err?.error?.message ?? this.translate.instant('stationQueue.messages.deactivateFailed'); this.cdr.detectChanges(); },
    });
  }
}
