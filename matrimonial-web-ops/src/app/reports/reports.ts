import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { merge } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { OpsReport, Page, ReportDecisionRequest, ReportEnforcementAction, ReportStatus } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import {
  REPORT_ACTION_OPTIONS,
  REPORTS_EMPTY_MESSAGE_KEY,
  REPORTS_PRIVILEGES,
  REPORTS_ROW_ACTION_PRIVILEGES,
  buildReportsColumns,
} from './reports.constants';

type Tab = 'pending' | 'all';

@Component({
  selector: 'app-reports',
  standalone: false,
  templateUrl: './reports.html',
  styleUrl: './reports.scss',
})
export class Reports implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = REPORTS_PRIVILEGES;

  columns = buildReportsColumns((key) => this.t(key));
  emptyMessage = this.t(REPORTS_EMPTY_MESSAGE_KEY);
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  reports: OpsReport[] = [];
  loading = false;
  errorMessage: string | null = null;
  activeTab: Tab = 'pending';
  actingId: string | null = null;

  page = 0;
  size = 20;
  hasMore = false;
  totalItems = 0;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.columns = buildReportsColumns((key) => this.t(key));
        this.emptyMessage = this.t(REPORTS_EMPTY_MESSAGE_KEY);
      });
    this.load();
  }

  /** Whether the actions column has anything to show for this user. */
  get canActOnRows(): boolean {
    return this.access.can(REPORTS_ROW_ACTION_PRIVILEGES);
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }

  setTab(tab: Tab): void {
    if (this.activeTab === tab) return;
    this.activeTab = tab;
    this.page = 0;
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    const status: ReportStatus | undefined = this.activeTab === 'pending' ? 'PENDING' : undefined;

    this.api
      .get<Page<OpsReport>>('/ops/reports', { status, page: this.page, size: this.size })
      .subscribe({
        next: (result) => {
          this.reports = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.errorMessage = this.t('matrimonyOps.reports.errors.load');
          this.loading = false;
        },
      });
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }

  dismiss(report: OpsReport): void {
    if (!this.access.can(REPORTS_PRIVILEGES.dismiss)) return;
    this.appDialog
      .confirm({
        icon: 'bi-slash-circle',
        title: this.t('matrimonyOps.reports.dismissDialog.title'),
        message: this.t('matrimonyOps.reports.dismissDialog.message'),
        confirmLabel: this.t('matrimonyOps.reports.dismissDialog.confirm'),
        withNotes: true,
        notesLabel: this.t('matrimonyOps.reports.dismissDialog.notes'),
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingId = report.id;
        this.api
          .post(`/ops/reports/${report.id}/dismiss`, { notes: notes || undefined })
          .subscribe({
            next: () => {
              this.actingId = null;
              this.toast.success(this.t('matrimonyOps.reports.toasts.dismissed'));
              this.load();
            },
            error: () => {
              this.actingId = null;
              this.toast.error(this.t('matrimonyOps.reports.toasts.dismissFailed'));
            },
          });
      });
  }

  takeAction(report: OpsReport): void {
    if (!this.access.can(REPORTS_PRIVILEGES.action)) return;
    this.appDialog
      .confirmWithSelection({
        icon: 'bi-shield-exclamation',
        title: this.t('matrimonyOps.reports.actionDialog.title'),
        message: this.t('matrimonyOps.reports.actionDialog.message'),
        confirmLabel: this.t('matrimonyOps.reports.actionDialog.confirm'),
        destructive: true,
        selectOptions: REPORT_ACTION_OPTIONS.map((option) => ({ value: option.value, label: this.t(option.labelKey) })),
        selectLabel: this.t('matrimonyOps.reports.actionDialog.selectLabel'),
        selectRequired: true,
        withNotes: true,
        notesLabel: this.t('matrimonyOps.reports.actionDialog.notesLabel'),
        notesRequired: true,
      })
      .subscribe((result) => {
        if (result === null) return;
        this.actingId = report.id;
        const body: ReportDecisionRequest = {
          notes: result.notes,
          enforcementAction: result.selected as ReportEnforcementAction,
        };
        this.api.post(`/ops/reports/${report.id}/action`, body).subscribe({
          next: () => {
            this.actingId = null;
            this.toast.success(this.t('matrimonyOps.reports.toasts.actioned'));
            this.load();
          },
          error: () => {
            this.actingId = null;
            this.toast.error(this.t('matrimonyOps.reports.toasts.actionFailed'));
          },
        });
      });
  }
}
