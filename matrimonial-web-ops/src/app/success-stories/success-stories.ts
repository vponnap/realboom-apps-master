import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { OpsSuccessStory, Page, ReviewStatus } from '../shared/models/models';
import { OPS_STYLE_SCOPE_CLASS } from '../shared/ops-style-scope.constants';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { StoryDecision, StoryDetailDialog } from './story-detail-dialog/story-detail-dialog';
import { STORIES_COLUMNS, STORY_STATUS_KEYS, SUCCESS_STORIES_PRIVILEGES } from './success-stories.constants';

type Tab = 'pending' | 'all';

@Component({
  selector: 'app-success-stories',
  standalone: false,
  templateUrl: './success-stories.html',
  styleUrl: './success-stories.scss',
})
export class SuccessStories implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = SUCCESS_STORIES_PRIVILEGES;
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;
  private languageSubscription?: Subscription;

  /** Headings and the status label come from translation keys, so the set is rebuilt on a language change. */
  columns: RouCommonTableColumn<OpsSuccessStory>[] = [];

  stories: OpsSuccessStory[] = [];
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
    private readonly dialog: MatDialog,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.rebuildColumns();
    this.languageSubscription = merge(this.translate.onLangChange, this.translate.onTranslationChange).subscribe(() =>
      this.rebuildColumns(),
    );
    this.load();
  }

  ngOnDestroy(): void {
    this.languageSubscription?.unsubscribe();
  }

  /** The actions column is shown only to someone who may approve or reject. */
  get canReview(): boolean {
    return this.access.can([SUCCESS_STORIES_PRIVILEGES.approve, SUCCESS_STORIES_PRIVILEGES.reject]);
  }

  private rebuildColumns(): void {
    this.columns = STORIES_COLUMNS.map(({ labelKey, ...rest }) => ({
      ...rest,
      label: this.translate.instant(labelKey),
      ...(rest.key === 'status' ? { render: (story: OpsSuccessStory) => this.statusLabel(story.status) } : {}),
    }));
  }

  /** Review status code as a label; unknown codes fall back to the code with spaces. */
  statusLabel(status: string | null | undefined): string {
    const code = status ?? '';
    const key = STORY_STATUS_KEYS[code];
    return key ? this.translate.instant(key) : code.replace('_', ' ');
  }

  /** Opens a story in full; a decision taken in the dialog is carried out here, with its usual confirmation. */
  openDetail(story: OpsSuccessStory): void {
    this.dialog
      .open<StoryDetailDialog, { story: OpsSuccessStory }, StoryDecision | undefined>(StoryDetailDialog, {
        data: { story },
        width: '640px',
        maxWidth: '95vw',
        maxHeight: '90vh',
        panelClass: OPS_STYLE_SCOPE_CLASS,
      })
      .afterClosed()
      .subscribe((decision) => {
        if (decision === 'approve') this.approve(story);
        else if (decision === 'reject') this.reject(story);
      });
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
    const status: ReviewStatus | undefined =
      this.activeTab === 'pending' ? 'PENDING_REVIEW' : undefined;

    this.api
      .get<Page<OpsSuccessStory>>('/ops/success-stories/review-queue', {
        status,
        page: this.page,
        size: this.size,
      })
      .subscribe({
        next: (result) => {
          this.stories = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.errorMessage = this.translate.instant('matrimonyOps.successStories.errors.load');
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

  approve(story: OpsSuccessStory): void {
    if (!this.access.can(SUCCESS_STORIES_PRIVILEGES.approve)) return;
    this.appDialog
      .confirm({
        icon: 'bi-stars',
        title: this.translate.instant('matrimonyOps.successStories.approveDialog.title'),
        message: this.translate.instant('matrimonyOps.successStories.approveDialog.message'),
        confirmLabel: this.translate.instant('matrimonyOps.successStories.approveDialog.confirm'),
        withNotes: true,
        notesLabel: this.translate.instant('matrimonyOps.successStories.approveDialog.notesLabel'),
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingId = story.id;
        this.api.post(`/ops/success-stories/${story.id}/approve`, notes ? { notes } : {}).subscribe({
          next: () => {
            this.actingId = null;
            this.toast.success(this.translate.instant('matrimonyOps.successStories.toasts.approved'));
            this.load();
          },
          error: () => {
            this.actingId = null;
            this.toast.error(this.translate.instant('matrimonyOps.successStories.toasts.approveFailed'));
          },
        });
      });
  }

  reject(story: OpsSuccessStory): void {
    if (!this.access.can(SUCCESS_STORIES_PRIVILEGES.reject)) return;
    this.appDialog
      .confirm({
        icon: 'bi-x-circle',
        title: this.translate.instant('matrimonyOps.successStories.rejectDialog.title'),
        message: this.translate.instant('matrimonyOps.successStories.rejectDialog.message'),
        confirmLabel: this.translate.instant('matrimonyOps.successStories.rejectDialog.confirm'),
        destructive: true,
        withNotes: true,
        notesLabel: this.translate.instant('matrimonyOps.successStories.rejectDialog.notesLabel'),
        notesRequired: true,
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingId = story.id;
        this.api.post(`/ops/success-stories/${story.id}/reject`, { notes }).subscribe({
          next: () => {
            this.actingId = null;
            this.toast.success(this.translate.instant('matrimonyOps.successStories.toasts.rejected'));
            this.load();
          },
          error: () => {
            this.actingId = null;
            this.toast.error(this.translate.instant('matrimonyOps.successStories.toasts.rejectFailed'));
          },
        });
      });
  }
}
