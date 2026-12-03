import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS } from '../../shared/ui/ui.constants';
import { VIKALP_DATE_FORMAT, VIKALP_DATE_TIME_FORMAT, VIKALP_SPECIAL_TRAIN_INCLUDED, VIKALP_TABLE_COLUMNS } from './vikalp.constants';
import { VikalpAllotment } from './vikalp.models';
import { TrainVikalpService } from './vikalp.service';

@Component({
  selector: 'app-train-admin-vikalp',
  standalone: false,
  templateUrl: './vikalp.html',
  styleUrl: './vikalp.scss',
})
export class TrainAdminVikalp implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainVikalpService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly columns: RouCommonTableColumn<VikalpAllotment>[] = this.buildColumns();
  rows: VikalpAllotment[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;

  /** Whether the server has more opt-ins beyond the current page. */
  get hasMore(): boolean {
    return this.page * this.pageSize < this.total;
  }

  ngOnInit(): void {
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
      .list(this.page, this.pageSize)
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
          this.errorMessage = this.errors.messageFor(e, 'adminTrainVikalp.loadError');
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

  private buildColumns(): RouCommonTableColumn<VikalpAllotment>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: VikalpAllotment) => string>> = {
      pnr: (row) => row.pnr || none(),
      clientTxnId: (row) => row.clientTxnId || String(row.bookingId),
      trainName: (row) => row.trainName || none(),
      journeyDate: (row) => this.dateCell(row.journeyDate, VIKALP_DATE_FORMAT) || none(),
      optedAt: (row) => this.dateCell(row.optedAt, VIKALP_DATE_TIME_FORMAT) || none(),
      selectedTrains: (row) => String(row.selectedTrains),
      specialTrainFlag: (row) =>
        this.translate.instant(
          row.specialTrainFlag === VIKALP_SPECIAL_TRAIN_INCLUDED ? 'adminTrainVikalp.special.included' : 'adminTrainVikalp.special.excluded',
        ),
      irctcMessage: (row) => row.irctcMessage || none(),
      optInCount: (row) => String(row.optInCount),
    };
    return VIKALP_TABLE_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }

  private dateCell(value: string | null, pattern: string): string {
    if (!value) return '';
    try {
      return this.rouTimezone.formatDateTime(value, pattern, this.locale) || value;
    } catch {
      return value;
    }
  }
}
