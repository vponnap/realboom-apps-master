import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { catchError, finalize, switchMap, takeUntil, tap } from 'rxjs/operators';
import { EMPTY } from 'rxjs';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import {
  AUDIT_DEFAULT_PAGE_SIZE,
  AUDIT_EVENT_TYPE_LABEL_KEYS,
  AUDIT_LIST_TIME_FORMAT,
  AUDIT_OUTCOME_CELL_TYPES,
  AUDIT_OUTCOME_LABEL_KEYS,
  AUDIT_OUTCOME_STATS,
  AUDIT_PAGE_SIZE_OPTIONS,
  AUDIT_PAGE_STAT_HINT_KEY,
  AUDIT_PAYLOAD_EXPORT_PERMISSION,
  AUDIT_PAYLOAD_PERMISSION,
  AUDIT_TAB_COLUMNS,
  AUDIT_TABS,
  AUDIT_TOTAL_STAT,
  AuditTabDef,
} from './audit-events.constants';
import { auditCellRaw, auditLabelKey, auditRowModel, auditSortByTime } from './audit-events.format';
import { AuditColumn, AuditEvent, AuditFacets, AuditFilter, AuditPage, AuditRow, AuditTabId } from './audit-events.models';
import { AuditEventsService } from './audit-events.service';

/** Audit & Communication Logs: tabs per event type sharing one filter bar, table, paginator and in-page detail section. */
@Component({
  selector: 'app-audit-events',
  standalone: false,
  templateUrl: './audit-events.html',
  styleUrl: './audit-events.scss',
})
export class AuditEvents implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly api = inject(AuditEventsService);
  private readonly auth = inject(AuthService);
  private readonly notify = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private readonly load$ = new Subject<void>();
  private scrollY = 0;
  private returnFocusTo: HTMLElement | null = null;

  readonly tabs = AUDIT_TABS;
  readonly pageSizeOptions: number[] = [...AUDIT_PAGE_SIZE_OPTIONS];

  activeTab: AuditTabDef = AUDIT_TABS[0];
  filter: AuditFilter = this.api.defaultFilter();
  facets: AuditFacets | null = null;
  /** Table columns of the open tab, with their headings in the user's language. */
  columns: RouCommonTableColumn<AuditRow>[] = this.buildColumns();

  /** Rows of the current page, in the order shown (server order is newest first). */
  events: AuditEvent[] = [];
  /** The same rows with their list view models (summary, actor, source) computed once per load. */
  rows: AuditRow[] = [];
  total = 0;
  /** One-based page number shown to the user. */
  page = 1;
  size = AUDIT_DEFAULT_PAGE_SIZE;
  sortDirection: 'asc' | 'desc' = 'desc';

  loading = false;
  hasError = false;
  exporting = false;
  lastUpdated: Date | null = null;
  selected: AuditEvent | null = null;

  readonly canExportPayloads = this.auth.canAccess(AUDIT_PAYLOAD_EXPORT_PERMISSION);
  readonly canViewPayload = this.auth.canAccess(AUDIT_PAYLOAD_PERMISSION);

  private get tabColumns(): readonly AuditColumn[] {
    return AUDIT_TAB_COLUMNS[this.activeTab.id];
  }

  /** Whether the open tab has an outcome column (screen views have none), so outcome counts make sense. */
  get showOutcomeStats(): boolean {
    return this.tabColumns.some((c) => AUDIT_OUTCOME_CELL_TYPES.includes(c.type));
  }

  /** Headline tiles: the grand total from the API, then (where the tab has outcomes) the counts over this page. */
  get statCards(): RouStatCardItem[] {
    const t = (key: string): string => this.translate.instant(key);
    const cards: RouStatCardItem[] = [
      { label: `${t(AUDIT_TOTAL_STAT.labelKey)} · ${t(AUDIT_TOTAL_STAT.hintKey)}`, value: this.total, icon: AUDIT_TOTAL_STAT.icon, tone: AUDIT_TOTAL_STAT.tone },
    ];
    if (this.showOutcomeStats) {
      for (const stat of AUDIT_OUTCOME_STATS) {
        cards.push({
          label: `${this.codeLabel(AUDIT_OUTCOME_LABEL_KEYS, stat.code)} · ${t(AUDIT_PAGE_STAT_HINT_KEY)}`,
          value: this.outcomeCount(stat.code),
          icon: stat.icon,
          tone: stat.tone,
        });
      }
    }
    return cards;
  }

  /** Rows of the current page with the given outcome. */
  outcomeCount(code: string): number {
    return this.events.filter((e) => e.outcome === code).length;
  }

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.total / this.size));
  }

  ngOnInit(): void {
    this.api
      .getFacets()
      .pipe(
        catchError(() => EMPTY), // dropdowns degrade to the built-in option lists
        takeUntil(this.destroy$),
      )
      .subscribe((facets) => (this.facets = facets));

    this.load$
      .pipe(
        tap(() => {
          this.loading = true;
          this.hasError = false;
        }),
        switchMap(() =>
          this.api.search(this.filter, this.activeTab.eventType, this.page - 1, this.size).pipe(
            tap((result) => this.applyPage(result)),
            catchError(() => {
              this.events = [];
              this.rows = [];
              this.total = 0;
              this.hasError = true;
              this.notify.error(this.translate.instant('adminAuditEvents.messages.loadFailed'));
              return EMPTY;
            }),
            finalize(() => (this.loading = false)),
          ),
        ),
        takeUntil(this.destroy$),
      )
      .subscribe();

    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.load$.next();
  }

  selectTab(tab: AuditTabDef): void {
    if (tab.id === this.activeTab.id) return;
    this.activeTab = tab;
    this.columns = this.buildColumns();
    this.page = 1;
    this.selected = null;
    this.load();
  }

  onApply(filter: AuditFilter): void {
    this.filter = filter;
    this.page = 1;
    this.load();
  }

  onReset(): void {
    this.filter = this.api.defaultFilter();
    this.page = 1;
    this.load();
  }

  toggleSort(): void {
    this.sortDirection = this.sortDirection === 'desc' ? 'asc' : 'desc';
    this.events = auditSortByTime(this.events, this.sortDirection);
    this.rows = this.events.map(auditRowModel);
  }

  goToPage(p: number): void {
    if (p < 1 || p > this.totalPages || p === this.page) return;
    this.page = p;
    this.load();
  }

  onPageSizeChange(size: number): void {
    this.size = Number(size);
    this.page = 1;
    this.load();
  }

  open(event: AuditEvent): void {
    if (!this.selected) {
      this.returnFocusTo = document.activeElement instanceof HTMLElement ? document.activeElement : null;
      this.scrollY = window.scrollY;
      window.scrollTo({ top: 0 });
    }
    this.selected = event;
  }

  /** A click on a table row opens that row's event. */
  openRow(row: AuditRow): void {
    this.open(row.event);
  }

  /** Back to the list: tab, filters, page and scroll are unchanged; focus returns to the originating row. */
  close(): void {
    this.selected = null;
    setTimeout(() => {
      window.scrollTo({ top: this.scrollY });
      this.returnFocusTo?.focus({ preventScroll: true });
    });
  }

  /** Detail action: back to the list, filtered to one request chain across all event types and dates. */
  showRelated(correlationId: string): void {
    this.activeTab = AUDIT_TABS[0];
    this.columns = this.buildColumns();
    this.filter = { ...this.api.defaultFilter(), from: '', correlationId };
    this.page = 1;
    this.selected = null;
    window.scrollTo({ top: 0 });
    this.load();
  }

  exportCsv(withPayloads: boolean): void {
    if (this.exporting) return;
    this.exporting = true;
    this.api
      .exportCsv(this.filter, this.activeTab.eventType, withPayloads)
      .pipe(
        finalize(() => (this.exporting = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (blob) => {
          this.download(blob, `${withPayloads ? 'audit-events-payloads' : 'audit-events'}-${new Date().toISOString().slice(0, 10)}.csv`);
          this.notify.success(this.translate.instant('adminAuditEvents.messages.exportDownloaded'));
        },
        error: (err: unknown) => {
          const key = this.api.classifyError(err) === 'forbidden' ? 'adminAuditEvents.messages.exportForbidden' : 'adminAuditEvents.messages.exportFailed';
          this.notify.error(this.translate.instant(key));
        },
      });
  }

  trackTab(_: number, t: AuditTabDef): AuditTabId {
    return t.id;
  }

  /** Translated label of an enum code, or the raw code when it has no key. */
  private codeLabel(map: Record<string, string>, code: string | null | undefined): string {
    const key = auditLabelKey(map, code);
    return key ? this.translate.instant(key) : (code ?? '');
  }

  /**
   * The open tab's columns as table columns: every cell becomes one line of text (two-part cells are joined with
   * a middle dot); enum codes are shown by their label, ids/paths/codes as received.
   */
  private buildColumns(): RouCommonTableColumn<AuditRow>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const ms = (): string => this.translate.instant('adminAuditEvents.common.ms');
    const join = (...parts: string[]): string => parts.filter(Boolean).join(' · ');
    const actorText = (row: AuditRow): string => (row.actor.labelKey ? this.translate.instant(row.actor.labelKey) : row.actor.text);
    const raw = (row: AuditRow, col: AuditColumn): string => auditCellRaw(row.event, col);
    const render = (col: AuditColumn): ((row: AuditRow) => string) => {
      switch (col.type) {
        case 'time':
          return (row) => this.rouTimezone.formatDateTime(row.event.occurredAt, AUDIT_LIST_TIME_FORMAT, this.locale);
        case 'summary':
          return (row) => join([row.summary.method, row.summary.primary || none()].filter(Boolean).join(' '), row.summary.secondary);
        case 'actor':
          return (row) => join(actorText(row), row.actor.shortId);
        case 'user':
          return (row) => (row.actor.shortId ? join(row.actor.shortId, actorText(row)) : actorText(row));
        case 'result':
          return (row) => (row.event.outcome ? join(this.codeLabel(AUDIT_OUTCOME_LABEL_KEYS, row.event.outcome), row.resultNote) : none());
        case 'outcome':
          return (row) => (row.event.outcome ? this.codeLabel(AUDIT_OUTCOME_LABEL_KEYS, row.event.outcome) : none());
        case 'source':
          return (row) => (row.source.labelKey ? this.translate.instant(row.source.labelKey) : row.source.text || none());
        case 'type':
          return (row) => this.codeLabel(AUDIT_EVENT_TYPE_LABEL_KEYS, row.event.eventType);
        case 'duration':
          return (row) => {
            const d = raw(row, col);
            return d ? `${d} ${ms()}` : none();
          };
        default:
          return (row) => raw(row, col) || none();
      }
    };
    return this.tabColumns.map((col) => ({ key: col.id, label: this.translate.instant(col.labelKey), render: render(col) }));
  }

  private applyPage(result: AuditPage<AuditEvent>): void {
    this.events = auditSortByTime(result.content, this.sortDirection);
    this.rows = this.events.map(auditRowModel);
    this.total = result.totalElements;
    this.lastUpdated = new Date();
  }

  private download(blob: Blob, filename: string): void {
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
  }
}
