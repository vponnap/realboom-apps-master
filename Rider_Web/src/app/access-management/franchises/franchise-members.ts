import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouApplicationsService, RouCommonTableColumn, RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { LIST_PAGE_SIZE_OPTIONS } from '../../shared/list-page.constants';
import { ACCESS_MANAGEMENT_BASE_PATH } from '../admin-form-page/admin-form-page.constants';
import { NotificationService } from '../../shared/services/notification-service';
import { FranchiseAddAgentDialog, FranchiseAddAgentDialogData } from './franchise-add-agent-dialog';
import { FranchiseAgentRemoval } from './franchise-agent-removal.service';
import { FranchiseApi } from './franchise-api';
import { FranchiseApplication, FranchiseMember, FranchiseMembers } from './franchise.models';
import {
  ADD_AGENT_DIALOG_TITLE_ID, ADD_AGENT_DIALOG_WIDTH, FRANCHISE_MEMBERS_PAGE_SIZE, FRANCHISE_MEMBERS_PRIVILEGES, MEMBER_STATUS_LABEL_KEYS,
  MEMBER_TYPE_LABEL_KEYS,
} from './franchise-members.constants';
import { dayOf, memberErrorKey } from './franchise-members.helpers';
import { isLastPage, labelKey } from './franchise-earnings.helpers';
import { usagePercent } from './franchises.helpers';

/**
 * Members and agents. On its own (route `franchise-members`) the screen is a tree (FranchiseMemberTree): every application, its
 * franchises and their agents, for all the organization's franchises (administrators) or the person's own (owners). An
 * administrator opening one franchise's members from the franchise list (route `franchises/:id/members`) gets that franchise's
 * places and paged members, and may add an agent (a dialog) and remove one with the administrator's own privileges.
 */
@Component({
  selector: 'app-franchise-members',
  standalone: false,
  templateUrl: './franchise-members.html',
  styleUrl: './franchises-list.scss',
})
export class FranchiseMembersScreen implements OnInit {
  readonly privileges = FRANCHISE_MEMBERS_PRIVILEGES;
  readonly pageSizeOptions = LIST_PAGE_SIZE_OPTIONS;
  pageSize = FRANCHISE_MEMBERS_PAGE_SIZE;
  /** Columns of the places grid and of the members grid (headings translated once the screen opens). */
  placeColumns: RouCommonTableColumn<FranchiseApplication>[] = [];
  memberColumns: RouCommonTableColumn<FranchiseMember>[] = [];
  readonly usagePercent = usagePercent;
  /** An administrator reading any franchise's members (route `franchises/:id/members`); adds and removes go through the admin calls. */
  adminMode = false;
  /** The code of the franchise an administrator is reading, when it could be read. */
  adminFranchiseCode = '';

  franchiseId = '';
  applicationCode = '';
  result: FranchiseMembers | null = null;
  page = 0;
  isLoading = false;
  errorMessage = '';

  constructor(
    private api: FranchiseApi,
    private notify: NotificationService,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
    private access: RouPrivilegeAccessService,
    private applications: RouApplicationsService,
    private timezone: RouTimezoneService,
    private route: ActivatedRoute,
    private router: Router,
    private removal: FranchiseAgentRemoval,
    private dialog: MatDialog,
  ) {}

  /** The day of an instant in the reader's (user or organisation) time zone. */
  day(instant: string | null | undefined): string {
    return dayOf(instant, this.timezone.effectiveTimezone());
  }

  /** The application's name, or its code while the names are not loaded. */
  appName(code: string | null | undefined): string {
    return this.applications.nameOf(code);
  }

  ngOnInit(): void {
    const heading = (key: string): string => this.translate.instant(`accessManagement.franchiseMembers.${key}`);
    this.placeColumns = [
      { key: 'applicationCode', label: heading('application') },
      { key: 'places', label: heading('places') },
      { key: 'fee', label: heading('fee') },
    ];
    this.memberColumns = [
      { key: 'fullName', label: heading('name') },
      { key: 'email', label: heading('email') },
      { key: 'phone', label: heading('phone') },
      { key: 'applicationCode', label: heading('application') },
      { key: 'memberType', label: heading('type') },
      { key: 'status', label: heading('status') },
      { key: 'onboardedAt', label: heading('onboarded') },
    ];
    this.applications.load().subscribe({ next: () => this.cdr.markForCheck(), error: () => undefined });
    const adminId = this.route.snapshot.data['admin'] === true ? this.route.snapshot.paramMap.get('id') : null;
    if (adminId) {
      this.openAsAdministrator(adminId);
    }
  }

  private openAsAdministrator(franchiseId: string): void {
    this.adminMode = true;
    this.franchiseId = franchiseId;
    if (this.access.can(this.privileges.readFranchise)) {
      this.api.byId(franchiseId).subscribe({
        next: (franchise) => { this.adminFranchiseCode = franchise.code; this.cdr.detectChanges(); },
        error: () => undefined,
      });
    }
    this.load();
  }

  /** The privilege behind the remove action: the owner's own, or the administrator's in the administrator's view. */
  get removePrivilege(): string {
    return this.adminMode ? this.privileges.adminRemoveAgent : this.privileges.removeAgent;
  }

  /** Takes an agent out of the franchise (as its owner, or as an administrator in that view); the list is read again afterwards. */
  removeAgent(member: FranchiseMember): void {
    this.removal.confirmAndRemove(this.franchiseId, member.memberId, member.fullName, this.adminMode).subscribe((removed) => {
      if (removed) {
        this.load(this.page);
      }
    });
  }

  /** The row action is for active agents only, never the owner. */
  /** Opens the agent's KYC page: their documents and whether they are verified. */
  openKyc(member: FranchiseMember): void {
    void this.router.navigate([ACCESS_MANAGEMENT_BASE_PATH, 'franchises', this.franchiseId, 'agents', member.memberId, 'kyc']);
  }

  canRemove(member: FranchiseMember): boolean {
    return member.memberType === 'AGENT' && member.status !== 'REMOVED';
  }

  /** The administrator adds an agent in a dialog, for an application of this franchise that has a place free; the list is read again after. */
  openAddAgent(): void {
    if (!this.adminMode || !this.result) {
      return;
    }
    this.dialog
      .open<FranchiseAddAgentDialog, FranchiseAddAgentDialogData, boolean>(FranchiseAddAgentDialog, {
        data: { franchiseId: this.franchiseId, franchiseCode: this.adminFranchiseCode, applications: this.result.applications },
        width: ADD_AGENT_DIALOG_WIDTH,
        maxWidth: '94vw',
        ariaLabelledBy: ADD_AGENT_DIALOG_TITLE_ID,
        restoreFocus: true,
      })
      .afterClosed()
      .subscribe((added) => {
        if (added) {
          this.load(this.page);
        }
      });
  }

  /** Reads one page of members for the chosen franchise and application; the places are read in the same call. */
  load(page = 0): void {
    const allowed = this.adminMode ? this.privileges.listAdminMembers : this.privileges.listMembers;
    if (!this.franchiseId || !this.access.can(allowed)) {
      this.result = null;
      return;
    }
    this.page = Math.max(page, 0);
    this.isLoading = true;
    this.errorMessage = '';
    const read = this.adminMode ? this.api.adminMembers(this.franchiseId, this.applicationCode, this.page, this.pageSize)
      : this.api.members(this.franchiseId, this.applicationCode, this.page, this.pageSize);
    read.subscribe({
      next: (result) => {
        this.result = result;
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: (err: { status?: number }) => {
        this.result = null;
        this.isLoading = false;
        this.errorMessage = this.translate.instant(memberErrorKey(err?.status));
        this.notify.error(this.errorMessage);
        this.cdr.detectChanges();
      },
    });
  }

  goToPage(page: number): void {
    this.load(page);
  }

  onPageSizeChange(size: number): void {
    this.pageSize = size;
    this.load(0);
  }

  chooseApplication(code: string): void {
    this.applicationCode = code;
    this.load();
  }

  get members(): FranchiseMember[] {
    return this.result?.members?.items ?? [];
  }

  get total(): number {
    return this.result?.members?.totalElements ?? 0;
  }

  get isFirstPage(): boolean {
    return this.page === 0;
  }

  get isLast(): boolean {
    return isLastPage(this.page, this.pageSize, this.total);
  }

  typeLabel(code: string): string {
    const key = labelKey(MEMBER_TYPE_LABEL_KEYS, code);
    return key ? this.translate.instant(key) : code;
  }

  statusLabel(code: string): string {
    const key = labelKey(MEMBER_STATUS_LABEL_KEYS, code);
    return key ? this.translate.instant(key) : code;
  }
}
