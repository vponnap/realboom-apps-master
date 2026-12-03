import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, takeUntil } from 'rxjs/operators';
import { PageView } from '../shared/models/api-envelopes.models';
import { ApiErrorService } from '../shared/services/api-error.service';
import { UserNamesService } from '../shared/services/user-names.service';
import { UserSummary } from '../shared/models/user-summary.models';
import { userLabel } from '../shared/utils/user-label.util';
import {
  CR_DEFAULT_PAGE_SIZE,
  CR_EMPTY_KEYS,
  CR_PAGE_SIZE_OPTIONS,
  CR_STATUS_FILTERS,
  CR_STATUS_LABEL_KEYS,
  CR_SUBJECT_TYPE_SUGGESTIONS,
  CR_TABLE_COLUMNS,
  CR_TABS,
  CR_TAB_LABEL_KEYS,
} from './change-requests.constants';
import { ChangeRequestStatus, ChangeRequestTab, ChangeRequestView, DateValue } from './change-requests.models';
import { ChangeRequestsService } from './change-requests.service';

/** Change requests list: tabs (all / mine / pending for me), filters, paged table. */
@Component({
  selector: 'app-change-requests',
  standalone: false,
  templateUrl: './change-requests.html',
  styleUrl: './change-requests.scss',
})
export class ChangeRequestsList implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(ChangeRequestsService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly userNames = inject(UserNamesService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly locale = inject(LOCALE_ID);

  /** Names of the people behind the user ids on screen; unresolved ids fall back to a short id. */
  private names = new Map<string, UserSummary>();

  private resolveNames(ids: Array<string | null | undefined>): void {
    this.userNames.resolve(ids).pipe(takeUntil(this.destroy$)).subscribe((found) => {
      this.names = new Map([...this.names, ...found]);
    });
  }

  /** "Display name (user name)" for a user id, else the short id. */
  who(id: string | null | undefined): string {
    return userLabel(id, this.names.get(id ?? ''));
  }
  private readonly destroy$ = new Subject<void>();
  private readonly filterChange$ = new Subject<void>();
  private loadSeq = 0;

  readonly tabs = CR_TABS;
  readonly tabKeys = CR_TAB_LABEL_KEYS;
  readonly statuses = CR_STATUS_FILTERS;
  readonly statusKeys = CR_STATUS_LABEL_KEYS;
  readonly subjectTypes = CR_SUBJECT_TYPE_SUGGESTIONS;
  readonly pageSizeOptions: number[] = [...CR_PAGE_SIZE_OPTIONS];
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<ChangeRequestView>[] = [];

  tab: ChangeRequestTab = 'all';
  status: ChangeRequestStatus | '' = '';
  subjectType = '';
  subjectId = '';
  page = 1;
  pageSize = CR_DEFAULT_PAGE_SIZE;

  rows: ChangeRequestView[] = [];
  total = 0;
  loading = false;
  errorMessage = '';

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.filterChange$.pipe(debounceTime(350), takeUntil(this.destroy$)).subscribe(() => {
      this.page = 1;
      this.load();
    });
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  selectTab(tab: ChangeRequestTab): void {
    if (tab === this.tab) return;
    this.tab = tab;
    this.page = 1;
    this.load();
  }

  /** Dropdown filters reload at once; text filters are debounced. */
  filtersChanged(immediate = false): void {
    if (immediate) {
      this.page = 1;
      this.load();
    } else {
      this.filterChange$.next();
    }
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

  /** Row click: open the request's detail page. */
  open(row: ChangeRequestView): void {
    void this.router.navigate([row.id], { relativeTo: this.route });
  }

  load(): void {
    const seq = ++this.loadSeq;
    this.loading = true;
    this.errorMessage = '';
    this.service
      .list(this.page, this.pageSize, {
        status: this.status,
        subjectType: this.subjectType,
        subjectId: this.subjectId,
        mine: this.tab === 'mine',
        pendingForMe: this.tab === 'pendingForMe',
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (view: PageView<ChangeRequestView>) => {
          if (seq !== this.loadSeq) return;
          this.rows = view.items;
          this.resolveNames(view.items.flatMap((r) => [r.maker, r.checker]));
          this.total = view.total;
          this.loading = false;
        },
        error: (err: unknown) => {
          if (seq !== this.loadSeq) return;
          this.rows = [];
          this.total = 0;
          this.loading = false;
          this.errorMessage = this.errors.messageFor(err, 'adminChangeRequests.loadError');
        },
      });
  }

  emptyKey(): string {
    return CR_EMPTY_KEYS[this.tab];
  }

  statusLabel(status: string): string {
    const key = CR_STATUS_LABEL_KEYS[status];
    return key ? this.translate.instant(key) : status;
  }

  private buildColumns(): RouCommonTableColumn<ChangeRequestView>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const date = (value: DateValue | null): string => (value === null ? none() : this.rouTimezone.formatDateTime(value, 'medium', this.locale));
    const renders: Readonly<Record<string, (row: ChangeRequestView) => string>> = {
      createdAt: (r) => date(r.createdAt),
      subjectType: (r) => `${r.subjectType} · ${r.subjectId}`,
      maker: (r) => this.who(r.maker),
      status: (r) => this.statusLabel(r.status),
      checker: (r) => r.checker || none(),
      decidedAt: (r) => date(r.decidedAt),
    };
    return CR_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
  }
}
