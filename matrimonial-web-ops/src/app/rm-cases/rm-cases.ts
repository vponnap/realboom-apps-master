import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, merge, takeUntil } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { Page, RmAssignment, StaffMember } from '../shared/models/models';
import { OPS_STYLE_SCOPE_CLASS } from '../shared/ops-style-scope.constants';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { StaffDirectoryService } from '../shared/services/staff-directory-service';
import { ToastService } from '../shared/services/toast-service';
import { RmNotesDialog } from './rm-notes-dialog/rm-notes-dialog';
import {
  RM_CASES_EMPTY_MESSAGE_KEY,
  RM_CASES_PRIVILEGES,
  RM_CASES_ROW_ACTION_PRIVILEGES,
  RM_AUTO_ALLOCATE,
  RM_CASES_TEXT_KEYS,
  RM_STAFF_PICKER_LIMIT,
  RM_STAFF_ROLE_CODE,
  createRmCasesColumns,
} from './rm-cases.constants';

@Component({
  selector: 'app-rm-cases',
  standalone: false,
  templateUrl: './rm-cases.html',
  styleUrl: './rm-cases.scss',
})
export class RmCases implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroy$ = new Subject<void>();

  readonly privileges = RM_CASES_PRIVILEGES;
  readonly autoAllocate = RM_AUTO_ALLOCATE;

  columns: RouCommonTableColumn<RmAssignment>[] = [];
  emptyMessage = '';
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  cases: RmAssignment[] = [];
  staff: StaffMember[] = [];
  loading = false;
  errorMessage: string | null = null;

  assigning = false;
  assignProfileId = '';
  /** '' means "assign to myself" - matches the API's own default-to-caller behavior. */
  assignToOpsUserId = '';

  reassigningProfileId: string | null = null;

  page = 0;
  size = 10;
  hasMore = false;
  totalItems = 0;

  constructor(
    private readonly api: ApiService,
    private readonly dialog: MatDialog,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
    private readonly directory: StaffDirectoryService,
  ) {}

  ngOnInit(): void {
    this.applyTexts();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.applyTexts());
    this.load();
    // The pickers only exist for users who can assign, and the staff lookup is its own privileged call.
    if (this.canAssign && this.access.can(RM_CASES_PRIVILEGES.staffDirectory)) {
      this.loadStaff();
    }
  }

  get canAssign(): boolean {
    return this.access.can(RM_CASES_PRIVILEGES.assign);
  }

  /** Whether the actions column has anything to show for this user. */
  get canActOnRows(): boolean {
    return this.access.can(RM_CASES_ROW_ACTION_PRIVILEGES);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Table headings are plain strings, so they are rebuilt whenever the language changes. */
  private applyTexts(): void {
    this.columns = createRmCasesColumns((key, params) => this.translate.instant(key, params));
    this.emptyMessage = this.translate.instant(RM_CASES_EMPTY_MESSAGE_KEY);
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

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    this.api
      .get<Page<RmAssignment>>('/ops/rm-assignments/mine', { page: this.page, size: this.size })
      .subscribe({
        next: (result) => {
          this.cases = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.errorMessage = this.translate.instant(RM_CASES_TEXT_KEYS.loadFailed);
          this.loading = false;
        },
      });
  }

  /**
   * Powers the "assign to" / "reassign to" pickers with the people UAM says hold the relationship-manager role.
   * Failing silently (empty list) is fine here - it just means those pickers show no options, not a broken page.
   */
  private loadStaff(): void {
    this.directory.byRole(RM_STAFF_ROLE_CODE, null, RM_STAFF_PICKER_LIMIT).subscribe({
      next: (people) => (this.staff = people),
      error: () => (this.staff = []),
    });
  }

  /** The name to show for a staff id, falling back to the id itself. */
  staffName(userId: string): string {
    const person = this.staff.find((candidate) => candidate.id === userId);
    return person?.displayName || person?.email || userId;
  }

  assignProfile(): void {
    const profileId = this.assignProfileId.trim();
    if (!profileId || !this.canAssign) return;
    this.assigning = true;
    const auto = this.assignToOpsUserId === RM_AUTO_ALLOCATE;
    const body = auto ? { auto: true } : this.assignToOpsUserId ? { opsUserId: this.assignToOpsUserId } : {};
    this.api.put(`/ops/profiles/${profileId}/rm-assignment`, body).subscribe({
      next: () => {
        this.assigning = false;
        this.assignProfileId = '';
        this.assignToOpsUserId = '';
        this.toast.success(this.translate.instant(auto ? RM_CASES_TEXT_KEYS.autoRequested : RM_CASES_TEXT_KEYS.assigned));
        this.load();
      },
      error: () => {
        this.assigning = false;
        this.toast.error(this.translate.instant(RM_CASES_TEXT_KEYS.assignFailed));
      },
    });
  }

  /**
   * Hands a case currently assigned to me off to a different ops user - reuses the
   * exact same PUT .../rm-assignment endpoint assignProfile() does, just with an
   * explicit opsUserId instead of the self-assign default. Confirmed first since it's
   * a real handoff, not a reversible toggle (matches this app's approve/reject pattern).
   */
  /** The row picker's change event: hand the chosen ops user to `reassign` and snap the picker back to its prompt. */
  onReassignPicked(rmCase: RmAssignment, event: Event): void {
    const select = event.target as HTMLSelectElement;
    const targetOpsUserId = select.value;
    select.value = '';
    this.reassign(rmCase, targetOpsUserId);
  }

  reassign(rmCase: RmAssignment, targetOpsUserId: string): void {
    if (!this.canAssign || !targetOpsUserId || targetOpsUserId === rmCase.opsUserId) return;
    const targetEmail = this.staffName(targetOpsUserId);

    this.appDialog
      .confirm({
        icon: 'bi-arrow-left-right',
        title: this.translate.instant(RM_CASES_TEXT_KEYS.confirmReassignTitle, { name: rmCase.profileFullName }),
        message: this.translate.instant(RM_CASES_TEXT_KEYS.confirmReassignMessage, { email: targetEmail }),
        confirmLabel: this.translate.instant(RM_CASES_TEXT_KEYS.confirmReassignLabel),
      })
      .subscribe((result) => {
        if (result === null) return;
        this.reassigningProfileId = rmCase.profileId;
        this.api
          .put(`/ops/profiles/${rmCase.profileId}/rm-assignment`, { opsUserId: targetOpsUserId })
          .subscribe({
            next: () => {
              this.reassigningProfileId = null;
              this.toast.success(this.translate.instant(RM_CASES_TEXT_KEYS.reassigned, { email: targetEmail }));
              this.load();
            },
            error: () => {
              this.reassigningProfileId = null;
              this.toast.error(this.translate.instant(RM_CASES_TEXT_KEYS.reassignFailed));
            },
          });
      });
  }

  openNotes(rmCase: RmAssignment): void {
    if (!this.access.can([RM_CASES_PRIVILEGES.noteList, RM_CASES_PRIVILEGES.noteCreate])) return;
    this.dialog.open(RmNotesDialog, {
      data: { profileId: rmCase.profileId, profileFullName: rmCase.profileFullName },
      width: '520px',
      maxWidth: '95vw',
      panelClass: OPS_STYLE_SCOPE_CLASS,
      maxHeight: '85vh',
    });
  }
}
