import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject, interval } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS } from '../shared/ui/ui.constants';
import {
  SOS_ACKNOWLEDGE_FROM,
  SOS_NOTE_MAX,
  SOS_POLL_MS,
  SOS_RESOLVE_FROM,
  SOS_STATUSES,
  SOS_STATUS_LABEL_KEYS,
  SOS_TABLE_COLUMNS,
  SOS_USER_TYPES,
  SOS_USER_TYPE_LABEL_KEYS,
  sosMapUrl,
} from './sos.constants';
import { SosAlert, SosTarget } from './sos.models';
import { SosService } from './sos.service';

@Component({
  selector: 'app-sos',
  standalone: false,
  templateUrl: './sos.html',
  styleUrl: './sos.scss',
})
export class Sos implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(SosService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly statuses = SOS_STATUSES;
  readonly userTypes = SOS_USER_TYPES;
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly noteMax = SOS_NOTE_MAX;
  readonly columns: RouCommonTableColumn<SosAlert>[] = this.buildColumns();

  rows: SosAlert[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  status = '';
  userType = '';
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;

  /** Alert awaiting the inline confirmation, and the move it will make. */
  pending: { alert: SosAlert; target: SosTarget } | null = null;
  saving = false;

  ngOnInit(): void {
    this.load();
    interval(SOS_POLL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => {
        // A background refresh must not replace the list under an open confirmation.
        if (!this.pending && !this.saving) this.load(true);
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  load(silent = false): void {
    if (!silent) this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .search(this.page, this.pageSize, this.status, this.userType)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminSos.loadError');
        },
      });
  }

  onFilter(): void {
    this.page = 1;
    this.pending = null;
    this.load();
  }

  onPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.load();
  }

  canAcknowledge(a: SosAlert): boolean {
    return SOS_ACKNOWLEDGE_FROM.includes(a.status);
  }

  canResolve(a: SosAlert): boolean {
    return SOS_RESOLVE_FROM.includes(a.status);
  }

  ask(alert: SosAlert, target: SosTarget): void {
    this.pending = { alert, target };
  }

  cancelAsk(): void {
    this.pending = null;
  }

  confirm(note: string): void {
    const p = this.pending;
    if (!p) return;
    this.saving = true;
    this.service
      .updateStatus(p.alert.id, { status: p.target, ...(note ? { note } : {}) })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.saving = false;
          this.pending = null;
          this.notifier.success(this.translate.instant(p.target === 'RESOLVED' ? 'adminSos.toast.resolved' : 'adminSos.toast.acknowledged'));
          this.load(true);
        },
        error: (e: unknown) => {
          this.saving = false;
          this.errors.notify(e, 'adminSos.errors.update');
          this.load(true);
        },
      });
  }

  statusLabel(code: string): string {
    return this.text(SOS_STATUS_LABEL_KEYS[code], code);
  }

  userTypeLabel(code: string | null): string {
    return code ? this.text(SOS_USER_TYPE_LABEL_KEYS[code], code) : '';
  }

  mapUrl(a: SosAlert): string | null {
    return a.lat !== null && a.lng !== null ? sosMapUrl(a.lat, a.lng) : null;
  }

  /** Column headings and cell text; ids, messages and notes are API data and shown as received. */
  private buildColumns(): RouCommonTableColumn<SosAlert>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const date = (iso: string | null, format: string): string => (iso ? this.rouTimezone.formatDateTime(iso, format, this.locale) : '');
    const renderers: Partial<Record<keyof SosAlert, (a: SosAlert) => string>> = {
      createdAt: (a) => date(a.createdAt, 'medium') || none(),
      rideId: (a) => a.rideId || none(),
      userType: (a) => `${this.userTypeLabel(a.userType)} · ${a.userId || none()}`,
      lat: (a) => (a.lat !== null && a.lng !== null ? `${a.lat}, ${a.lng}` : none()),
      message: (a) => a.message || none(),
      status: (a) =>
        a.escalatedAt
          ? `${this.statusLabel(a.status)} · ${this.translate.instant('adminSos.escalatedAt', { date: date(a.escalatedAt, 'short') })}`
          : this.statusLabel(a.status),
      handledAt: (a) => [date(a.handledAt, 'short'), a.handledBy, a.resolutionNote].filter(Boolean).join(' · ') || none(),
    };
    return SOS_TABLE_COLUMNS.map((col) => ({ key: col.key, label: this.translate.instant(col.labelKey), render: renderers[col.key] }));
  }

  private text(key: string | undefined, fallback: string): string {
    if (!key) return fallback;
    const text = this.translate.instant(key);
    return text === key ? fallback : text;
  }
}
