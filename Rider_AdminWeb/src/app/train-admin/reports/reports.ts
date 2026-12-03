import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouAmountLike, rouAmountValue } from 'rou-shared-lib';
import { Observable, Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { DEFAULT_GROUPING, GROUPINGS, GROUPING_LABEL_KEYS } from './reports.constants';
import { BlockState, ClassDistribution, CsvReportKind, PerformanceReport, ReportGrouping, ReportQuery, TdrReport } from './reports.models';
import { TrainReportsService } from './reports.service';
import { barPercent, defaultRange, isValidRange, maxOf } from './reports.utils';

function emptyBlock<T>(): BlockState<T> {
  return { loading: false, error: '', data: null };
}

@Component({
  selector: 'app-train-admin-reports',
  standalone: false,
  templateUrl: './reports.html',
  styleUrl: './reports.scss',
})
export class TrainAdminReports implements OnInit, OnDestroy {
  private readonly service = inject(TrainReportsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();
  private generation$ = new Subject<void>();

  readonly groupings = GROUPINGS;
  readonly range = defaultRange();

  readonly form = this.fb.nonNullable.group({
    from: [this.range.from, Validators.required],
    to: [this.range.to, Validators.required],
    grouping: [DEFAULT_GROUPING as ReportGrouping, Validators.required],
  });

  classDistribution: BlockState<ClassDistribution> = emptyBlock();
  performance: BlockState<PerformanceReport> = emptyBlock();
  tdr: BlockState<TdrReport> = emptyBlock();
  downloading: CsvReportKind | null = null;
  rangeInvalid = false;
  private query: ReportQuery | null = null;

  ngOnInit(): void {
    this.generate();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.generation$.complete();
  }

  groupingLabel(g: ReportGrouping): string {
    return GROUPING_LABEL_KEYS[g];
  }

  generate(): void {
    const value = this.form.getRawValue();
    this.rangeInvalid = !isValidRange(value.from, value.to);
    if (this.form.invalid || this.rangeInvalid) {
      this.form.markAllAsTouched();
      return;
    }
    const q: ReportQuery = { from: value.from, to: value.to, grouping: value.grouping };
    this.query = q;
    this.generation$.next();
    this.run(this.loadingBlock<ClassDistribution>(), this.service.classDistribution(q), (b) => (this.classDistribution = b), 'adminTrainReports.classes.error');
    this.run(this.loadingBlock<PerformanceReport>(), this.service.performance(q), (b) => (this.performance = b), 'adminTrainReports.performance.error');
    this.run(this.loadingBlock<TdrReport>(), this.service.tdr(q), (b) => (this.tdr = b), 'adminTrainReports.tdr.error');
  }

  download(kind: CsvReportKind): void {
    if (!this.query || this.downloading) return;
    this.downloading = kind;
    this.service
      .downloadCsv(kind, this.query)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.downloading = null;
          this.notifier.success(this.translate.instant('adminTrainReports.csv.done'));
        },
        error: (e: unknown) => {
          this.downloading = null;
          this.errors.notify(e, 'adminTrainReports.csv.error');
        },
      });
  }

  // ---- chart helpers for the template ----
  get classMaxBookings(): number {
    return maxOf((this.classDistribution.data?.rows ?? []).map((r) => r.bookings));
  }

  get classMaxRevenue(): number {
    return maxOf((this.classDistribution.data?.rows ?? []).map((r) => rouAmountValue(r.revenue) ?? 0));
  }

  get tdrMax(): number {
    return maxOf((this.tdr.data?.timeSeries ?? []).flatMap((r) => [r.cancelled, r.refunded]));
  }

  /** Bar width of a count or an amount (`{ code, value }` or a legacy number) against `max`. */
  pct(value: RouAmountLike, max: number): number {
    return barPercent(rouAmountValue(value) ?? 0, max);
  }

  trackByIndex(i: number): number {
    return i;
  }

  private loadingBlock<T>(): BlockState<T> {
    return { ...emptyBlock<T>(), loading: true };
  }

  private run<T>(initial: BlockState<T>, source: Observable<T>, set: (b: BlockState<T>) => void, fallbackKey: string): void {
    set(initial);
    source.pipe(takeUntil(this.generation$), takeUntil(this.destroy$)).subscribe({
      next: (data) => set({ loading: false, error: '', data }),
      error: (e: unknown) => set({ loading: false, error: this.errors.messageFor(e, fallbackKey), data: null }),
    });
  }
}
