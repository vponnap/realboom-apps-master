import { ChangeDetectorRef, Component, Inject, LOCALE_ID, OnInit, inject } from '@angular/core';

import { RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { MatDialog } from '@angular/material/dialog';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import { TranslateService } from '@ngx-translate/core';
import { AdminUserDialog } from './admin-user-dialog/admin-user-dialog';
import {
  ADMIN_USERS_PAGE_SIZE_OPTIONS,
  ADMIN_USERS_STAT_TILES,
  ADMIN_USERS_TABLE_COLUMNS,
  ADMIN_USER_TOGGLE_STATUS_PRIVILEGE,
  AdminUsersStatId,
  SUPER_ADMIN_ROLE,
} from './admin-users.constants';

export interface AdminUserRecord {
  id: string;
  fullName: string;
  email: string;
  role: string;
  active: boolean;
  totpEnabled: boolean;
  forcePasswordChange: boolean;
  permissions: string[];
  lastLoginAt?: string;
  createdAt?: string;
}

interface AdminUsersPage {
  content: AdminUserRecord[];
  totalElements: number;
  totalPages: number;
  currentPage: number;
  pageSize: number;
  first: boolean;
  last: boolean;
}

interface WrappedResponse<T> {
  status: boolean;
  data?: T;
}

@Component({
  standalone: false,
  selector: 'app-admin-users',
  templateUrl: './admin-users.html',
  styleUrls: ['./admin-users.scss'],
})
export class AdminUsers implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  users: AdminUserRecord[] = [];
  columns: RouCommonTableColumn<AdminUserRecord>[] = [];
  isLoading = false;
  hasError = false;
  togglingId: string | null = null;
  removingId: string | null = null;
  lastUpdated: Date | null = null;
  page = 1;
  limit = 20;
  total = 0;
  readonly pageSizeOptions = ADMIN_USERS_PAGE_SIZE_OPTIONS;
  private readonly access = inject(RouPrivilegeAccessService);

  /** Whether the signed-in user may activate/deactivate staff (the status stays visible either way). */
  get canToggleStatus(): boolean {
    return this.access.can(ADMIN_USER_TOGGLE_STATUS_PRIVILEGE);
  }

  get activeUserCount(): number {
    return this.users.filter(u => u.active).length;
  }
  get totpEnabledCount(): number {
    return this.users.filter(u => u.totpEnabled).length;
  }
  get superAdminCount(): number {
    return this.users.filter(u => u.role === SUPER_ADMIN_ROLE).length;
  }

  /** Headline tiles; "active" and "2FA" count the current page only, "total" is the API total. */
  get statCards(): RouStatCardItem[] {
    const values: Record<AdminUsersStatId, string | number> = {
      totalUsers: this.total,
      activeThisPage: `${this.activeUserCount} / ${this.users.length}`,
      twoFaEnabled: this.totpEnabledCount,
      superAdmins: this.superAdminCount,
    };
    return ADMIN_USERS_STAT_TILES.map((tile) => ({
      label: this.translate.instant(tile.labelKey),
      value: values[tile.id],
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  get totalPages(): number { return Math.max(1, Math.ceil(this.total / this.limit)); }

  /** Footer page change (1-based). */
  onPageChange(page: number): void {
    if (page < 1 || page === this.page) return;
    this.page = page;
    this.loadUsers();
  }

  onPageSizeChange(size: number): void {
    this.limit = size;
    this.page = 1;
    this.loadUsers();
  }

  constructor(
    private api: ApiService,
    public auth: AuthService,
    private notification: NotificationService,
    private appDialog: AppDialogService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Inject(LOCALE_ID) private locale: string,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.loadUsers();
  }

  loadUsers(): void {
    this.isLoading = true;
    this.hasError = false;
    this.api.get<AdminUsersPage | WrappedResponse<AdminUsersPage>>('/admin/admin-users', { page: this.page - 1, size: this.limit })
      .subscribe({
      next: (response) => {
        const page = this.resolvePage(response);
        this.users = page?.content ?? [];
        this.total = page?.totalElements ?? this.users.length;
        this.lastUpdated = new Date();
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.users = [];
        this.hasError = true;
        this.isLoading = false;
        this.cdr.detectChanges();
      },
    });
  }

  private resolvePage(response: AdminUsersPage | WrappedResponse<AdminUsersPage> | null | undefined): AdminUsersPage | null {
    if (!response) {
      return null;
    }
    if ('data' in response) {
      return (response as WrappedResponse<AdminUsersPage>).data ?? null;
    }
    return response as AdminUsersPage;
  }

  openCreateDialog(): void {
    const ref = this.dialog.open(AdminUserDialog, {
      width: '480px',
      maxHeight: '90vh',
      disableClose: false,
      data: null,
    });
    ref.afterClosed().subscribe((created) => {
      if (created) {
        this.loadUsers();
      }
    });
  }

  editUser(user: AdminUserRecord): void {
    this.api.get<AdminUserRecord>(`/admin/admin-users/${user.id}`).subscribe({
      next: (detail) => {
        const ref = this.dialog.open(AdminUserDialog, {
          width: '480px',
          maxHeight: '90vh',
          disableClose: false,
          data: detail,
        });
        ref.afterClosed().subscribe((updated) => {
          if (updated) this.loadUsers();
        });
      },
      error: (err) => this.notification.error(err?.error?.detail || this.translate.instant('adminUsers.messages.loadDetailsFailed')),
    });
  }

  toggleActive(user: AdminUserRecord): void {
    if (this.isSelf(user)) return;
    this.togglingId = user.id;
    const newState = !user.active;
    this.api.post<void>(`/admin/admin-users/${user.id}/toggle-status`).subscribe({
      next: () => {
        this.notification.success(this.translate.instant(newState ? 'adminUsers.messages.userActivated' : 'adminUsers.messages.userDeactivated'));
        this.loadUsers();
        this.togglingId = null;
      },
      error: (err) => {
        this.notification.error(err?.error?.detail || this.translate.instant('adminUsers.messages.updateFailed'));
        this.togglingId = null;
      },
    });
  }

  removeUser(user: AdminUserRecord): void {
    if (this.isSelf(user)) return;
    this.appDialog.confirm({
      title: this.translate.instant('adminUsers.removeDialog.title'),
      message: this.translate.instant('adminUsers.removeDialog.message', { name: user.fullName, email: user.email }),
      icon: 'bi-person-x',
      variant: 'danger',
      confirmText: this.translate.instant('adminUsers.removeDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.removingId = user.id;
      this.api.delete<void>(`/admin/admin-users/${user.id}`).subscribe({
        next: () => {
          this.notification.success(this.translate.instant('adminUsers.messages.userRemoved'));
          this.loadUsers();
          this.removingId = null;
        },
        error: (err) => {
          this.notification.error(err?.error?.detail || this.translate.instant('adminUsers.messages.removeFailed'));
          this.removingId = null;
        },
      });
    });
  }

  isSelf(user: AdminUserRecord): boolean {
    return user.id === this.auth.currentUser?.id;
  }

  /** Translated role label; falls back to the prettified code for roles without a translation key. */
  formatRole(role: string): string {
    const key = `adminUsers.roles.${role}`;
    const label = this.translate.instant(key);
    return label !== key ? label : (role || '').replace(/_/g, ' ');
  }

  formatDate(iso?: string): string {
    if (!iso) return this.translate.instant('adminShared.fields.none');
    return this.rouTimezone.formatDateTime(iso, 'mediumDate', this.locale) + ', ' + this.rouTimezone.formatDateTime(iso, 'shortTime', this.locale);
  }

  private buildColumns(): RouCommonTableColumn<AdminUserRecord>[] {
    const t = (key: string, params?: Record<string, unknown>) => this.translate.instant(key, params);
    const renderers: Record<string, (user: AdminUserRecord) => string> = {
      user: (u) => `${u.fullName} · ${u.email}`,
      role: (u) => this.formatRole(u.role),
      status: (u) => t(u.active ? 'adminUsers.status.active' : 'adminUsers.status.inactive'),
      twoFa: (u) => t(u.totpEnabled ? 'adminUsers.twoFa.enabled' : 'adminUsers.twoFa.notSetUp'),
      flags: (u) => {
        const flags: string[] = [];
        if (u.forcePasswordChange) flags.push(t('adminUsers.mustChangePassword'));
        if (u.permissions?.length) flags.push(t('adminUsers.permsCount', { count: u.permissions.length }));
        return flags.length ? flags.join(' · ') : t('adminShared.fields.none');
      },
      lastLoginAt: (u) => this.formatDate(u.lastLoginAt),
      createdAt: (u) => this.formatDate(u.createdAt),
    };
    return ADMIN_USERS_TABLE_COLUMNS.map((col) => ({
      key: col.key,
      label: t(col.labelKey),
      render: renderers[col.key],
    }));
  }
}
