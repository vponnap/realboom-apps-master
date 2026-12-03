import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import {
  ALERTS_LIST_LIMIT,
  ALERT_DATE_FORMAT,
  ALERT_SEVERITIES,
  ALERT_SEVERITY_LABEL_KEYS,
  ALERT_TABLE_COLUMNS,
  ALERT_TYPE_DESCRIPTION_KEYS,
  ALERT_TYPE_LINKS,
  ALERT_TYPE_TITLE_KEYS,
} from './alerts.constants';
import { formatTrainMoney } from '../bookings/bookings.service';
import { TrainAlert } from './alerts.models';
import { TrainAlertsService } from './alerts.service';

@Component({
  selector: 'app-train-admin-alerts',
  standalone: false,
  templateUrl: './alerts.html',
  styleUrl: './alerts.scss',
})
export class TrainAdminAlerts implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainAlertsService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly severities = ALERT_SEVERITIES;
  columns: RouCommonTableColumn<TrainAlert>[] = [];
  all: TrainAlert[] = [];
  severity = '';
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;

  get rows(): TrainAlert[] {
    return this.severity ? this.all.filter((a) => a.severity === this.severity) : this.all;
  }

  get limitReached(): boolean {
    return this.all.length >= ALERTS_LIST_LIMIT;
  }

  count(severity: string): number {
    return this.all.filter((a) => a.severity === severity).length;
  }

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list()
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (rows) => {
          this.loading = false;
          this.all = rows;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainAlerts.loadError');
        },
      });
  }

  select(severity: string): void {
    this.severity = this.severity === severity ? '' : severity;
  }

  title(type: string): string {
    return this.text(ALERT_TYPE_TITLE_KEYS[type], type);
  }

  description(type: string): string {
    return this.text(ALERT_TYPE_DESCRIPTION_KEYS[type], '');
  }

  severityLabel(code: string): string {
    return this.text(ALERT_SEVERITY_LABEL_KEYS[code], code);
  }

  link(type: string): string | null {
    return ALERT_TYPE_LINKS[type] ?? null;
  }

  /** Column headings in the current language plus the plain-text cell renderers. */
  private buildColumns(): RouCommonTableColumn<TrainAlert>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renderers: Readonly<Record<string, (row: TrainAlert) => string>> = {
      severity: (a) => this.severityLabel(a.severity),
      type: (a) => this.title(a.type),
      description: (a) => this.description(a.type),
      booking: (a) => a.clientTxnId || String(a.bookingId),
      pnr: (a) => a.pnr || none(),
      amount: (a) => formatTrainMoney(a.amount, this.locale) || none(),
      occurredAt: (a) => (a.occurredAt ? this.rouTimezone.formatDateTime(a.occurredAt, ALERT_DATE_FORMAT, this.locale) : none()),
    };
    return ALERT_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }

  private text(key: string | undefined, fallback: string): string {
    if (!key) return fallback;
    const text = this.translate.instant(key);
    return text === key ? fallback : text;
  }
}
