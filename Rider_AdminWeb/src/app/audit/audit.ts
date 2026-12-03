import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { AuditEventsService } from '../audit-events/audit-events.service';
import { AuditFilter } from '../audit-events/audit-events.models';
import { NotificationService } from '../shared/services/notification-service';
import { UserNamesService } from '../shared/services/user-names.service';
import { DEFAULT_PAGE_SIZE_OPTIONS, KeyValueItem, StatusTone } from '../shared/ui/ui.constants';
import { UserSummary } from '../shared/models/user-summary.models';
import { actionFilter, headerRows, payloadStateForStatus, prettyBody, toAuditLog, withPayload } from './audit-event.mapper';
import {
  AUDIT_ACTION_OPTIONS,
  AUDIT_LOG_TABLE_COLUMNS,
  AUDIT_OUTCOME_QUERY_VALUES,
  AUDIT_STAT_CARDS,
  AUDIT_TABS,
  AuditTab,
  AUDIT_COUNT_PAGE_SIZE,
  AUDIT_DETAIL_LABEL_KEYS,
  AUDIT_RESULT_LABEL_KEYS,
} from './audit.constants';
import { AuditLog, AuditStats } from './audit.models';
import { formatAdminDateTime } from '../shared/utils/admin-date.helpers';
import { AUDIT_OPAQUE_ID } from './audit.constants';

/**
 * Audit Logs: every audited call and message on the platform, read from the central audit trail (Rider_AuditService).
 * The list, counts, detail, payload (headers and bodies) and export all come from it; the screen's layout is unchanged.
 */
@Component({
  selector: 'app-audit',
  standalone: false,
  templateUrl: './audit.html',
  styleUrls: ['./audit.scss'],
})
export class Audit implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  logs: AuditLog[] = [];
  total = 0;
  page = 1;
  limit = 20;
  isLoading = false;
  hasError = false;
  isExporting = false;
  selectedLog: AuditLog | null = null;
  lastUpdated: Date | null = null;

  auditStats: AuditStats | null = null;
  /** The counts as headline tiles; empty until the counts arrive. */
  statCards: RouStatCardItem[] = [];
  statsLoading = false;

  filterForm!: FormGroup;
  /** Set by a link's `outcome` query parameter (e.g. the failed uploads link); cleared with the filters. */
  outcomeFilter = '';

  readonly actionOptions = AUDIT_ACTION_OPTIONS;
  readonly tabs = AUDIT_TABS;
  activeTab: AuditTab = AUDIT_TABS[0];
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly columns: RouCommonTableColumn<AuditLog>[];

  constructor(
    private fb: FormBuilder,
    private events: AuditEventsService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    private userNames: UserNamesService,
    private route: ActivatedRoute,
  ) {
    this.columns = this.buildColumns();
  }

  /** Column headings and cell text of the list; actions, endpoints and ids are API data and shown as received. */
  private buildColumns(): RouCommonTableColumn<AuditLog>[] {
    const none = (): string => this.t('adminShared.fields.none');
    const renderers: Record<string, (log: AuditLog) => string> = {
      timestamp: (log) => this.formatTimestamp(log.timestamp),
      actor: (log) => [this.displayActor(log), this.displayActorSub(log)].filter(Boolean).join(' · '),
      role: (log) => this.formatRole(this.displayRole(log)) || none(),
      action: (log) => log.action,
      endpoint: (log) => [log.httpMethod, log.endpoint].filter(Boolean).join(' ') || none(),
      resource: (log) => [this.displayResourceType(log), this.formatResourceId(this.displayResourceId(log))].filter(Boolean).join(' ') || none(),
      result: (log) => this.getResultLabel(this.displayResult(log)),
    };
    return AUDIT_LOG_TABLE_COLUMNS.map((col) => ({ key: col.key, label: this.t(col.labelKey), render: renderers[col.key] }));
  }

  ngOnInit(): void {
    this.filterForm = this.fb.group({
      from_date: [''],
      to_date: [''],
      action: [''],
      actor: [''],
    });
    this.applyQueryParams();
    this.loadStats();
    this.loadLogs();
  }

  /** `?tab=DOCUMENTS&outcome=FAILURE` opens that tab with that outcome filter (links from other screens). */
  private applyQueryParams(): void {
    const q = this.route.snapshot.queryParamMap;
    const tab = AUDIT_TABS.find((t) => t.id === q.get('tab'));
    if (tab) this.activeTab = tab;
    const outcome = (q.get('outcome') ?? '').toUpperCase();
    this.outcomeFilter = AUDIT_OUTCOME_QUERY_VALUES.includes(outcome) ? outcome : '';
  }

  clearOutcomeFilter(): void {
    this.outcomeFilter = '';
    this.page = 1;
    this.loadStats();
    this.loadLogs();
  }

  selectTab(tab: AuditTab): void {
    if (tab.id === this.activeTab.id) return;
    this.activeTab = tab;
    this.selectedLog = null;
    this.page = 1;
    this.loadStats();
    this.loadLogs();
  }

  /** The form as a query filter for the central audit trail. */
  private currentFilter(extra: Partial<AuditFilter> = {}): AuditFilter {
    const fv = this.filterForm.value;
    const action = actionFilter(fv.action ?? '');
    return {
      ...this.events.defaultFilter(),
      from: fv.from_date ? `${fv.from_date}T00:00` : '',
      to: fv.to_date ? `${fv.to_date}T23:59` : '',
      userId: (fv.actor ?? '').trim(),
      method: action.method,
      path: action.path,
      feature: this.activeTab.feature ?? '',
      outcome: this.outcomeFilter,
      ...extra,
    };
  }

  /** Total, today, success and failure counts: four one-row queries; only `totalElements` is used. */
  loadStats(): void {
    this.statsLoading = true;
    const startOfToday = new Date();
    startOfToday.setHours(0, 0, 0, 0);
    const base = { ...this.events.defaultFilter(), from: '', to: '', feature: this.activeTab.feature ?? '' };
    const count = (extra: Partial<AuditFilter>) =>
      this.events.search({ ...base, ...extra }, this.activeTab.eventType, 0, AUDIT_COUNT_PAGE_SIZE);
    forkJoin({
      total: count({}),
      today: count({ from: this.events.toLocalInput(startOfToday) }),
      success: count({ outcome: 'SUCCESS' }),
      failure: count({ outcome: 'FAILURE' }),
    })
      .pipe(finalize(() => { this.statsLoading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: ({ total, today, success, failure }) => {
          const all = total.totalElements;
          this.auditStats = {
            totalLogs: all,
            todayCount: today.totalElements,
            successCount: success.totalElements,
            failureCount: failure.totalElements,
            successRate: all > 0 ? Math.round((success.totalElements / all) * 100) : 0,
          };
          this.statCards = this.toStatCards(this.auditStats);
          this.cdr.detectChanges();
        },
        error: () => {},
      });
  }

  loadLogs(): void {
    this.isLoading = true;
    this.hasError = false;
    this.events.search(this.currentFilter(), this.activeTab.eventType, this.page - 1, this.limit)
      .pipe(finalize(() => this.finishLoading('isLoading')))
      .subscribe({
        next: (data) => {
          this.logs = (data.content ?? []).map(toAuditLog);
          this.total = data.totalElements ?? 0;
          this.lastUpdated = new Date();
          this.resolveActors();
        },
        error: () => {
          this.logs = [];
          this.total = 0;
          this.hasError = true;
          this.notify.error(this.translate.instant('adminAudit.messages.loadFailed'));
        },
      });
  }

  /** Looks up who the user ids on screen belong to and fills in their name and e-mail. */
  private resolveActors(): void {
    const ids = this.logs.map((l) => l.adminUserId);
    this.userNames.resolve(ids).subscribe((found) => {
      if (found.size === 0) return;
      this.logs = this.logs.map((l) => this.withActor(l, found));
      if (this.selectedLog) this.selectedLog = this.withActor(this.selectedLog, found);
      this.cdr.detectChanges();
    });
  }

  private withActor(log: AuditLog, found: Map<string, UserSummary>): AuditLog {
    const user = log.adminUserId ? found.get(log.adminUserId) : undefined;
    if (!user) return log;
    return { ...log, adminUserName: user.displayName || user.userName, adminUserEmail: user.email };
  }

  applyFilters(): void {
    this.page = 1;
    this.loadLogs();
  }

  clearFilters(): void {
    this.filterForm.reset({ from_date: '', to_date: '', action: '', actor: '' });
    this.outcomeFilter = '';
    this.page = 1;
    this.loadLogs();
  }

  private toStatCards(stats: AuditStats): RouStatCardItem[] {
    return AUDIT_STAT_CARDS.map((card) => ({
      label: this.t(card.labelKey),
      value: card.field === 'successRate' ? `${stats.successRate}%` : stats[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** CSV comes from the audit trail's export; JSON is the rows currently on screen. */
  exportData(format: 'csv' | 'json'): void {
    if (this.isExporting) return;
    this.isExporting = true;
    if (format === 'json') {
      this.saveBlob(new Blob([JSON.stringify(this.logs, null, 2)], { type: 'application/json' }), 'json');
      this.finishLoading('isExporting');
      return;
    }
    this.events.exportCsv(this.currentFilter(), this.activeTab.eventType, false)
      .pipe(finalize(() => this.finishLoading('isExporting')))
      .subscribe({
        next: (blob) => this.saveBlob(blob, 'csv'),
        error: () => this.notify.error(this.translate.instant('adminAudit.messages.exportFailed')),
      });
  }

  private saveBlob(blob: Blob, format: 'csv' | 'json'): void {
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', `audit_export.${format}`);
    document.body.appendChild(link);
    link.click();
    link.parentNode?.removeChild(link);
    window.URL.revokeObjectURL(url);
    this.notify.success(this.translate.instant('adminAudit.messages.exportDownloaded', { format: format.toUpperCase() }));
  }

  /** Opens the detail; for an access event the stored headers and bodies are fetched on top of the row. */
  viewLog(log: AuditLog): void {
    this.selectedLog = log;
    if (log.adminUserId && !log.adminUserName) this.resolveActors();
    const id = Number(log.id);
    if (log.eventType !== 'ACCESS' || Number.isNaN(id)) {
      this.cdr.detectChanges();
      return;
    }
    this.events.getPayload(id).subscribe({
      next: (payload) => {
        if (this.selectedLog?.id === log.id) this.selectedLog = withPayload(log, payload);
        this.cdr.detectChanges();
      },
      error: (err: unknown) => {
        const status = err instanceof HttpErrorResponse ? err.status : 0;
        if (this.selectedLog?.id === log.id) this.selectedLog = { ...log, payloadState: payloadStateForStatus(status) };
        this.cdr.detectChanges();
      },
    });
  }

  closeDetail(): void {
    this.selectedLog = null;
  }

  refresh(): void {
    this.loadStats();
    this.loadLogs();
  }

  onPage(page: number): void {
    this.page = page;
    this.loadLogs();
  }

  onPageSize(size: number): void {
    this.limit = size;
    this.page = 1;
    this.loadLogs();
  }

  resultTone(result: string): StatusTone {
    return result === 'success' || result === 'true' ? 'success' : 'danger';
  }

  private t(key: string): string {
    return this.translate.instant(key);
  }

  actorItems(log: AuditLog): KeyValueItem[] {
    return [
      { label: this.t('adminAudit.drawer.name'), value: log.adminUserName },
      { label: this.t('adminAudit.drawer.email'), value: log.adminUserEmail },
      { label: this.t('adminAudit.table.role'), value: this.formatRole(this.displayRole(log)) },
      { label: this.t('adminAudit.drawer.userId'), value: log.adminUserId || log.admin_user_id, mono: true, copyable: true },
      { label: this.t('adminAudit.table.ipAddress'), value: this.displayIp(log), mono: true },
      { label: this.t('adminAudit.drawer.userAgent'), value: log.userAgent },
    ];
  }

  actionItems(log: AuditLog): KeyValueItem[] {
    return [
      { label: this.t('adminAudit.table.action'), value: log.action, mono: true },
      { label: this.t('adminAudit.drawer.httpMethod'), value: log.httpMethod },
      { label: this.t('adminAudit.table.endpoint'), value: log.endpoint, mono: true },
      { label: this.t('adminAudit.drawer.type'), value: this.displayResourceType(log) },
      { label: this.t('adminAudit.drawer.resourceId'), value: this.displayResourceId(log), mono: true },
      { label: this.t('adminAudit.table.result'), value: this.getResultLabel(this.displayResult(log)), tone: this.resultTone(this.displayResult(log)) },
      { label: this.t('adminAudit.drawer.errorCode'), value: log.errorCode, mono: true },
      { label: this.t('adminAudit.table.timestamp'), value: this.formatTimestamp(log.timestamp) },
      { label: this.t('adminAudit.drawer.logId'), value: log.id || log.log_id, mono: true, copyable: true },
    ];
  }

  sourceItems(log: AuditLog): KeyValueItem[] {
    return [
      { label: this.t('adminAudit.drawer.eventType'), value: log.eventType },
      { label: this.t('adminAudit.drawer.sourceService'), value: log.sourceService, mono: true },
      { label: this.t('adminAudit.drawer.statusCode'), value: log.statusCode, mono: true },
      { label: this.t('adminAudit.drawer.duration'), value: log.durationMs != null ? `${log.durationMs} ms` : null, mono: true },
      { label: this.t('adminAudit.drawer.appChannel'), value: log.appChannel },
      { label: this.t('adminAudit.drawer.correlationId'), value: log.correlationId, mono: true, copyable: true },
      { label: this.t('adminAudit.drawer.requestId'), value: log.requestId, mono: true },
    ];
  }

  detailItems(log: AuditLog): KeyValueItem[] {
    return this.detailRows(log).map((r) => ({ label: r.label, value: r.value, mono: true }));
  }

  headerItems(headers: Record<string, string> | null | undefined): KeyValueItem[] {
    return this.headerList(headers).map((h) => ({ label: h.name, value: h.value, mono: true }));
  }

  /** Pretty-printed object for the before/after snapshot blocks, or an em dash. */
  formatPayload(payload: Record<string, unknown> | null | undefined): string {
    return payload ? JSON.stringify(payload, null, 2) : '—';
  }

  /** Pretty-printed stored body (JSON is indented), or an em dash. */
  bodyText(text: string | null | undefined): string {
    return text ? prettyBody(text) : '—';
  }

  headerList(headers: Record<string, string> | null | undefined): Array<{ name: string; value: string }> {
    return headerRows(headers);
  }

  /** The event's `details` attributes as label/value rows, with readable labels. */
  detailRows(log: AuditLog): Array<{ label: string; value: string }> {
    return Object.entries(log.details ?? {}).map(([key, value]) => ({ label: this.detailLabel(key), value: String(value) }));
  }

  private detailLabel(key: string): string {
    const known = AUDIT_DETAIL_LABEL_KEYS[key];
    if (known) return this.translate.instant(known);
    const spaced = key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/[_-]+/g, ' ').trim().toLowerCase();
    return spaced.charAt(0).toUpperCase() + spaced.slice(1);
  }

  formatTimestamp(ts: string): string {
    return formatAdminDateTime(this.rouTimezone, ts);
  }

  /** Name, else e-mail, else a short id; events with no signed-in person read as System. */
  displayActor(log: AuditLog): string {
    if (log.adminUserName || log.adminUserEmail) return (log.adminUserName || log.adminUserEmail) as string;
    const id = log.adminUserId || log.admin_user_id;
    return id ? '#' + id.slice(-8) : this.translate.instant('adminAudit.table.system');
  }

  displayActorSub(log: AuditLog): string | null {
    if (log.adminUserName && log.adminUserEmail) return log.adminUserEmail;
    if (log.adminUserName && !log.adminUserEmail) return log.adminUserId ? '#' + log.adminUserId.slice(-8) : null;
    return log.sourceService && !(log.adminUserId || log.admin_user_id) ? log.sourceService : null;
  }

  formatRole(role: string | null): string {
    if (!role) return '';
    return role.replace(/_/g, ' ');
  }

  /** An opaque id (a UUID or other long hex/number id) is shortened to its last 8 characters; a readable key such as a screen key (admin.finance) is shown whole. */
  formatResourceId(id: string | null): string {
    if (!id) return '';
    return id.length > 12 && AUDIT_OPAQUE_ID.test(id) ? '#' + id.slice(-8) : id;
  }

  displayRole(log: AuditLog): string | null { return log.adminRole ?? log.role; }
  displayResourceType(log: AuditLog): string | null { return log.resourceType ?? log.resource_type; }
  displayResourceId(log: AuditLog): string | null { return log.resourceId ?? log.resource_id; }
  displayIp(log: AuditLog): string | null { return log.ipAddress ?? log.ip_address; }

  /** Display label for a result value; unknown backend values are shown as-is. */
  getResultLabel(result: string): string {
    const key = AUDIT_RESULT_LABEL_KEYS[result];
    return key ? this.translate.instant(key) : result;
  }

  displayResult(log: AuditLog): string {
    if (log.result) return log.result;
    return log.success === false ? 'failed' : 'success';
  }

  private finishLoading(flag: 'isLoading' | 'isExporting'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }
}
