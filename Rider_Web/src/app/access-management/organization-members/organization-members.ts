import { ChangeDetectorRef, Component, Input, OnChanges } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Observable, forkJoin, map } from 'rxjs';
import { RouLookupService, RouPickerPage } from 'rou-shared-lib';
import { NotificationService } from '../../shared/services/notification-service';
import { SearchApiService, UAM_SEARCH_MODELS } from '../../shared/services/search-api-service';
import { UamService } from '../../shared/services/uam-service';
import { TenantMemberView, TenantMembershipStatus, UamUser } from '../../shared/models/uam.models';
import { errorDetail } from '../admin-form.utils';
import {
  MEMBERS_PAGE_SIZE, ORGANIZATION_MEMBER_PRIVILEGES, organizationMembersPath,
} from './organization-members.constants';

/**
 * Who belongs to one organization. One account can belong to several organizations; here staff add an existing account to
 * this one, pause or remove a member, or bring them back. Shown on the organization's edit page.
 */
@Component({
  selector: 'app-organization-members',
  standalone: false,
  templateUrl: './organization-members.html',
  styleUrl: './organization-members.scss',
})
export class OrganizationMembers implements OnChanges {
  @Input({ required: true }) tenantId!: string;

  readonly privileges = ORGANIZATION_MEMBER_PRIVILEGES;
  readonly pageSize = MEMBERS_PAGE_SIZE;

  rows: TenantMemberView[] = [];
  page = 0;
  totalPages = 0;
  totalElements = 0;
  isLoading = false;
  busy = false;

  constructor(
    private uam: UamService,
    private searchApi: SearchApiService,
    private notify: NotificationService,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
    private lookup: RouLookupService,
  ) {}

  ngOnChanges(): void {
    this.page = 0;
    this.load();
  }

  load(): void {
    this.isLoading = true;
    this.uam.list<TenantMemberView>(organizationMembersPath(this.tenantId), this.page, this.pageSize).subscribe({
      next: (result) => {
        this.rows = result.content ?? [];
        this.totalElements = result.totalElements ?? this.rows.length;
        this.totalPages = result.totalPages ?? 1;
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: (err: unknown) => this.fail(err, 'accessManagement.organizations.members.messages.loadFailed'),
    });
  }

  goTo(page: number): void {
    if (page < 0 || page >= this.totalPages) return;
    this.page = page;
    this.load();
  }

  isMember(user: UamUser): boolean {
    return this.rows.some((row) => row.membership.userId === user.id && row.membership.status === 'ACTIVE');
  }

  /** Opens the paged search dialog; everyone ticked who is not already an active member is added to the organization. */
  addPeople(): void {
    this.lookup.open<UamUser>({
      title: this.translate.instant('accessManagement.organizations.members.pickTitle'),
      subtitle: this.translate.instant('accessManagement.organizations.members.pickSubtitle'),
      multiple: true,
      idOf: (user) => user.id,
      columns: [
        { key: 'userName', label: this.translate.instant('accessManagement.organizations.members.colUserName') },
        { key: 'displayName', label: this.translate.instant('accessManagement.organizations.members.colName'), render: (user) => user.displayName || user.userName },
        { key: 'email', label: this.translate.instant('accessManagement.organizations.members.colEmail') },
      ],
      chipLabel: (user) => user.displayName || user.userName,
      fetch: (query, page, size) => this.findUsers(query, page, size),
    }).subscribe((chosen) => {
      const toAdd = (chosen ?? []).filter((user) => !this.isMember(user));
      if (toAdd.length === 0) return;
      this.run(
        forkJoin(toAdd.map((user) => this.uam.create(organizationMembersPath(this.tenantId), { userId: user.id }))),
        'accessManagement.organizations.members.messages.added',
      );
    });
  }

  setStatus(row: TenantMemberView, status: TenantMembershipStatus): void {
    this.run(
      this.uam.update(organizationMembersPath(this.tenantId), row.membership.userId, { status }),
      'accessManagement.organizations.members.messages.updated',
    );
  }

  nameOf(row: TenantMemberView): string {
    return row.displayName || row.userName || row.membership.userId;
  }

  trackRow(_: number, row: TenantMemberView): string {
    return row.membership.id;
  }

  private findUsers(query: string, page: number, size: number): Observable<RouPickerPage<UamUser>> {
    return this.searchApi.searchRows(UAM_SEARCH_MODELS.users, { userName: query }, page, size)
      .pipe(map((result) => ({ items: result.content ?? [], total: result.totalElements })));
  }

  private run(call: Observable<unknown>, successKey: string): void {
    this.busy = true;
    call.subscribe({
      next: () => {
        this.busy = false;
        this.notify.success(this.translate.instant(successKey));
        this.load();
      },
      error: (err: unknown) => this.fail(err, 'accessManagement.organizations.members.messages.actionFailed'),
    });
  }

  private fail(err: unknown, fallbackKey: string): void {
    this.isLoading = false;
    this.busy = false;
    this.notify.error(errorDetail(err) ?? this.translate.instant(fallbackKey));
    this.cdr.detectChanges();
  }
}
