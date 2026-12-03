import { formatNumber } from '@angular/common';
import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS, statusTone, StatusTone } from '../../shared/ui/ui.constants';
import { DEFAULT_GROUPING, GROUPINGS, GROUPING_LABEL_KEYS } from '../reports/reports.constants';
import { ReportGrouping } from '../reports/reports.models';
import { defaultRange, isValidRange } from '../reports/reports.utils';
import {
  REPORT_JOB_CELL_SEPARATOR,
  REPORT_JOB_DATE_FORMAT,
  REPORT_JOB_DATE_TIME_FORMAT,
  REPORT_JOB_DEFAULT_FORMAT,
  REPORT_JOB_DEFAULT_KIND,
  REPORT_JOB_FORMATS,
  REPORT_JOB_KINDS,
  REPORT_JOB_KIND_LABEL_KEYS,
  REPORT_JOB_PERIOD_SEPARATOR,
  REPORT_JOB_POLL_MS,
  REPORT_JOB_STATUS_LABEL_KEYS,
  REPORT_JOB_STATUS_TONES,
  REPORT_JOB_TABLE_COLUMNS,
} from './report-jobs.constants';
import { ReportJob, ReportJobFormat, ReportJobKind } from './report-jobs.models';
import { TrainReportJobsService, isActiveJob } from './report-jobs.service';

/** Background train reports: ask for a report, watch it finish, download the file. */
@Component({
  selector: 'app-train-admin-report-jobs',
  standalone: false,
  templateUrl: './report-jobs.html',
  styleUrl: './report-jobs.scss',
})
export class TrainAdminReportJobs implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainReportJobsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();
  private pollTimer: ReturnType<typeof setTimeout> | null = null;

  readonly kinds = REPORT_JOB_KINDS;
  readonly formats = REPORT_JOB_FORMATS;
  readonly groupings = GROUPINGS;
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly columns: RouCommonTableColumn<ReportJob>[] = this.buildColumns();
  private readonly range = defaultRange();

  readonly form = this.fb.nonNullable.group({
    kind: [REPORT_JOB_DEFAULT_KIND as ReportJobKind, Validators.required],
    format: [REPORT_JOB_DEFAULT_FORMAT as ReportJobFormat, Validators.required],
    from: [this.range.from, Validators.required],
    to: [this.range.to, Validators.required],
    grouping: [DEFAULT_GROUPING as ReportGrouping, Validators.required],
  });

  rows: ReportJob[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;
  submitting = false;
  rangeInvalid = false;
  downloadingId: number | null = null;

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.cancelPoll();
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  kindLabel(kind: string): string {
    return REPORT_JOB_KIND_LABEL_KEYS[kind] ?? '';
  }

  groupingLabel(grouping: string): string {
    return GROUPING_LABEL_KEYS[grouping as ReportGrouping] ?? '';
  }

  statusLabel(status: string): string {
    return REPORT_JOB_STATUS_LABEL_KEYS[status] ?? '';
  }

  tone(status: string): StatusTone {
    return statusTone(REPORT_JOB_STATUS_TONES, status);
  }

  canDownload(job: ReportJob): boolean {
    return job.status === 'COMPLETED' && !!job.file_name;
  }

  /** Whether the server has more exports beyond the current page. */
  get hasMore(): boolean {
    return this.page * this.pageSize < this.total;
  }

  /** Reloads the list; when a job is still queued or running, it checks again shortly. */
  load(silent = false): void {
    this.cancelPoll();
    if (!silent) {
      this.loading = true;
    }
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list(this.page, this.pageSize)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
          this.lastUpdated = new Date();
          this.schedulePoll();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainReportJobs.loadError');
        },
      });
  }

  submit(): void {
    const value = this.form.getRawValue();
    this.rangeInvalid = !isValidRange(value.from, value.to);
    if (this.form.invalid || this.rangeInvalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting = true;
    this.service
      .submit({ kind: value.kind, format: value.format, from_date: value.from, to_date: value.to, grouping: value.grouping })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.submitting = false;
          this.notifier.success(this.translate.instant('adminTrainReportJobs.submitted'));
          this.page = 1;
          this.load();
        },
        error: (e: unknown) => {
          this.submitting = false;
          this.errors.notify(e);
        },
      });
  }

  download(job: ReportJob): void {
    this.downloadingId = job.id;
    this.service
      .download(job)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => (this.downloadingId = null),
        error: (e: unknown) => {
          this.downloadingId = null;
          this.errors.notify(e);
        },
      });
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

  private buildColumns(): RouCommonTableColumn<ReportJob>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const label = (key: string, code: string): string => (key ? this.translate.instant(key) : code);
    const renders: Readonly<Record<string, (row: ReportJob) => string>> = {
      kind: (row) => label(this.kindLabel(row.kind), row.kind),
      format: (row) => row.format.toUpperCase(),
      from_date: (row) => `${this.dateCell(row.from_date, REPORT_JOB_DATE_FORMAT)}${REPORT_JOB_PERIOD_SEPARATOR}${this.dateCell(row.to_date, REPORT_JOB_DATE_FORMAT)}`,
      status: (row) => [label(this.statusLabel(row.status), row.status), row.failure_reason].filter(Boolean).join(REPORT_JOB_CELL_SEPARATOR),
      requested_at: (row) => this.dateCell(row.requested_at, REPORT_JOB_DATE_TIME_FORMAT),
      expires_at: (row) => (row.expires_at ? this.dateCell(row.expires_at, REPORT_JOB_DATE_TIME_FORMAT) : none()),
      size_bytes: (row) => (row.size_bytes !== null ? formatNumber(row.size_bytes, this.locale) : none()),
    };
    return REPORT_JOB_TABLE_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private dateCell(value: string | null, pattern: string): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, pattern, this.locale) || value;
    } catch {
      return value;
    }
  }

  private schedulePoll(): void {
    if (this.rows.some(isActiveJob)) {
      this.pollTimer = setTimeout(() => this.load(true), REPORT_JOB_POLL_MS);
    }
  }

  private cancelPoll(): void {
    if (this.pollTimer !== null) {
      clearTimeout(this.pollTimer);
      this.pollTimer = null;
    }
  }
}
