import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TRAIN_DEFAULT_PAGE_SIZE, TRAIN_PAGE_SIZE_OPTIONS } from '../train-admin.constants';
import {
  EMPTY_STATUS_COUNTS,
  IRCTC_LINKED_DATE_FORMAT,
  IRCTC_STATUS_LABEL_KEYS,
  IRCTC_STATUS_TABS,
  IRCTC_TABLE_COLUMNS,
  SEARCH_DEBOUNCE_MS,
} from './irctc-accounts.constants';
import { IrctcAccountAdmin, IrctcStatusCounts, IrctcStatusTab } from './irctc-accounts.models';
import { TrainIrctcAccountsService } from './irctc-accounts.service';

@Component({
  selector: 'app-train-admin-irctc-accounts',
  standalone: false,
  templateUrl: './irctc-accounts.html',
  styleUrl: './irctc-accounts.scss',
})
export class TrainAdminIrctcAccounts implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(TrainIrctcAccountsService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly tabs = IRCTC_STATUS_TABS;
  readonly pageSizeOptions: number[] = [...TRAIN_PAGE_SIZE_OPTIONS];

  columns: RouCommonTableColumn<IrctcAccountAdmin>[] = [];
  rows: IrctcAccountAdmin[] = [];
  counts: IrctcStatusCounts = EMPTY_STATUS_COUNTS;
  total = 0;
  page = 1;
  pageSize = TRAIN_DEFAULT_PAGE_SIZE;
  status: IrctcStatusTab = 'All';
  query = '';
  loading = true;
  errorMessage = '';

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.search$.pipe(debounceTime(SEARCH_DEBOUNCE_MS), takeUntil(this.destroy$)).subscribe(() => this.load(1));
    this.load(1);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  onQueryChange(): void {
    this.search$.next();
  }

  selectTab(tab: IrctcStatusTab): void {
    if (tab === this.status) return;
    this.status = tab;
    this.load(1);
  }

  load(page: number = this.page): void {
    this.page = page;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list(page, this.pageSize, { status: this.status, query: this.query })
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.loading = false;
          this.rows = res.items;
          this.total = res.total;
          this.counts = res.statusCounts;
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainIrctc.loadError');
        },
      });
  }

  setPageSize(size: number): void {
    this.pageSize = size;
    this.load(1);
  }

  count(tab: IrctcStatusTab): number {
    return this.counts[tab] ?? 0;
  }

  statusLabel(code: string): string {
    const key = IRCTC_STATUS_LABEL_KEYS[code?.toUpperCase()];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  owner(row: IrctcAccountAdmin): string {
    return row.userName || row.userPhone || '';
  }

  /** Column headings in the current language plus the plain-text cell renderers. */
  private buildColumns(): RouCommonTableColumn<IrctcAccountAdmin>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renderers: Readonly<Record<string, (row: IrctcAccountAdmin) => string>> = {
      userName: (r) => this.owner(r) || none(),
      userPhone: (r) => r.userPhone || none(),
      isPrimary: (r) => this.translate.instant(r.isPrimary ? 'adminShared.fields.yes' : 'adminShared.fields.no'),
      status: (r) => this.statusLabel(r.status),
      createdAt: (r) => (r.createdAt ? this.rouTimezone.formatDateTime(r.createdAt, IRCTC_LINKED_DATE_FORMAT, this.locale) : none()),
    };
    return IRCTC_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }
}
