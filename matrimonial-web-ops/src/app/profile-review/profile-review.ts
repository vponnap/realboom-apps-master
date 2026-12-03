import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, catchError, merge, takeUntil } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { OpsProfile, Page, ReviewStatus } from '../shared/models/models';
import { OPS_STYLE_SCOPE_CLASS } from '../shared/ops-style-scope.constants';
import { ApiService } from '../shared/services/api-service';
import { ProfileSearchService } from '../shared/services/profile-search-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { ProfileDetailDialog } from './profile-detail-dialog/profile-detail-dialog';
import {
  PROFILE_REVIEW_CONFIRM_KEYS,
  PROFILE_REVIEW_EMPTY_MESSAGE_KEY,
  PROFILE_REVIEW_LOAD_FAILED_KEY,
  PROFILE_REVIEW_PRIVILEGES,
  PROFILE_REVIEW_ROW_ACTION_PRIVILEGES,
  PROFILE_REVIEW_TOAST_KEYS,
  createProfileReviewColumns,
} from './profile-review.constants';

type Tab = 'pending' | 'all';

@Component({
  selector: 'app-profile-review',
  standalone: false,
  templateUrl: './profile-review.html',
  styleUrl: './profile-review.scss',
})
export class ProfileReview implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroy$ = new Subject<void>();

  readonly privileges = PROFILE_REVIEW_PRIVILEGES;

  columns: RouCommonTableColumn<OpsProfile>[] = [];
  emptyMessage = '';
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  profiles: OpsProfile[] = [];
  loading = false;
  errorMessage: string | null = null;
  activeTab: Tab = 'pending';

  page = 0;
  size = 20;
  hasMore = false;
  totalItems = 0;

  actingId: string | null = null;

  constructor(
    private readonly api: ApiService,
    private readonly profileSearch: ProfileSearchService,
    private readonly dialog: MatDialog,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.applyTexts();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.applyTexts());
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Table headings and cell texts are plain strings, so they are rebuilt whenever the language changes. */
  private applyTexts(): void {
    this.columns = createProfileReviewColumns((key, params) => this.translate.instant(key, params));
    this.emptyMessage = this.translate.instant(PROFILE_REVIEW_EMPTY_MESSAGE_KEY);
  }

  /** Whether the actions column has anything to show for this user. */
  get canActOnRows(): boolean {
    return this.access.can(PROFILE_REVIEW_ROW_ACTION_PRIVILEGES);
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

    // The queue is read from the search index (getall API), one page at a time. If the index cannot answer (down,
    // not reindexed, no search privilege), the matrimony API's own queue endpoint is used so reviewers are never blocked.
    this.profileSearch
      .profiles(status, this.page, this.size)
      .pipe(catchError(() =>
        this.api.get<Page<OpsProfile>>('/ops/profiles/review-queue', { status, page: this.page, size: this.size })))
      .subscribe({
        next: (result) => {
          this.profiles = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.errorMessage = this.translate.instant(PROFILE_REVIEW_LOAD_FAILED_KEY);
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

  openDetail(profile: OpsProfile): void {
    this.api.get<OpsProfile>(`/ops/profiles/${profile.id}`).subscribe({
      next: (full) => {
        const ref = this.dialog.open(ProfileDetailDialog, {
          data: { profile: full },
          width: '640px',
          maxWidth: '95vw',
          panelClass: OPS_STYLE_SCOPE_CLASS,
          maxHeight: '90vh',
        });
        ref.afterClosed().subscribe((changed) => {
          if (changed) this.load();
        });
      },
      error: () => this.toast.error(this.translate.instant(PROFILE_REVIEW_TOAST_KEYS.detailFailed)),
    });
  }

  approve(profile: OpsProfile, event: Event): void {
    event.stopPropagation();
    if (!this.access.can(PROFILE_REVIEW_PRIVILEGES.approve)) return;
    this.appDialog
      .confirm({
        icon: 'bi-check-circle',
        title: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.approve.title, { name: profile.fullName }),
        message: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.approve.message),
        confirmLabel: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.approve.confirmLabel),
        withNotes: true,
        notesLabel: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.approve.notesLabel),
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingId = profile.id;
        this.api
          .post(`/ops/profiles/${profile.id}/approve`, { notes: notes || undefined })
          .subscribe({
            next: () => {
              this.actingId = null;
              this.toast.success(this.translate.instant(PROFILE_REVIEW_TOAST_KEYS.approved));
              this.load();
            },
            error: () => {
              this.actingId = null;
              this.toast.error(this.translate.instant(PROFILE_REVIEW_TOAST_KEYS.approveFailed));
            },
          });
      });
  }

  reject(profile: OpsProfile, event: Event): void {
    event.stopPropagation();
    if (!this.access.can(PROFILE_REVIEW_PRIVILEGES.reject)) return;
    this.appDialog
      .confirm({
        icon: 'bi-x-circle',
        title: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.reject.title, { name: profile.fullName }),
        message: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.reject.message),
        confirmLabel: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.reject.confirmLabel),
        destructive: true,
        withNotes: true,
        notesLabel: this.translate.instant(PROFILE_REVIEW_CONFIRM_KEYS.reject.notesLabel),
        notesRequired: true,
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.actingId = profile.id;
        this.api.post(`/ops/profiles/${profile.id}/reject`, { notes }).subscribe({
          next: () => {
            this.actingId = null;
            this.toast.success(this.translate.instant(PROFILE_REVIEW_TOAST_KEYS.rejected));
            this.load();
          },
          error: () => {
            this.actingId = null;
            this.toast.error(this.translate.instant(PROFILE_REVIEW_TOAST_KEYS.rejectFailed));
          },
        });
      });
  }
}
