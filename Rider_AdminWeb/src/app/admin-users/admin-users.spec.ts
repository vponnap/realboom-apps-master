import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import { AdminUserDialog } from './admin-user-dialog/admin-user-dialog';
import { AdminUserRecord, AdminUsers } from './admin-users';
import { ADMIN_USER_TOGGLE_STATUS_PRIVILEGE } from './admin-users.constants';

const user = (id: string, over: Partial<AdminUserRecord> = {}): AdminUserRecord => ({
  id, fullName: `User ${id}`, email: `${id}@x.com`, role: 'MANAGER', active: true, totpEnabled: false, forcePasswordChange: false, permissions: [], ...over,
});

describe('AdminUsers screen', () => {
  const api = { get: vi.fn(), post: vi.fn(), delete: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const matDialog = { open: vi.fn() };
  const tz = { formatDateTime: vi.fn(), formatLocale: vi.fn().mockReturnValue('LOCALE'), effectiveTimezone: vi.fn().mockReturnValue('UTC') };
  let closed: Subject<unknown>;
  let access: PrivilegeStub;
  let fixture: ComponentFixture<AdminUsers>;
  let c: AdminUsers;

  const list = [
    user('me', { role: 'SUPER_ADMIN', totpEnabled: true, forcePasswordChange: true, permissions: ['A', 'B'], lastLoginAt: '2026-01-01', createdAt: '2025-01-01' }),
    user('u2', { active: false }),
  ];

  beforeEach(async () => {
    access = new PrivilegeStub([]);
    closed = new Subject<unknown>();
    api.get.mockReset().mockReturnValue(of({ content: list, totalElements: 25 }));
    api.post.mockReset().mockReturnValue(of(undefined));
    api.delete.mockReset().mockReturnValue(of(undefined));
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    notify.success.mockReset();
    notify.error.mockReset();
    tz.formatDateTime.mockReset().mockImplementation((_v: string, fmt: string) => fmt);
    matDialog.open.mockReset().mockImplementation(() => ({ afterClosed: () => closed.asObservable() }));
    await TestBed.configureTestingModule({
      declarations: [AdminUsers],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialog, useValue: matDialog },
        { provide: AuthService, useValue: { currentUser: { id: 'me' } } },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AdminUsers);
    c = fixture.componentInstance;
  });

  it('loads staff and computes headline numbers', () => {
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/admin-users', { page: 0, size: 20 });
    expect(c.users).toHaveLength(2);
    expect(c.total).toBe(25);
    expect(c.totalPages).toBe(2);
    expect(c.activeUserCount).toBe(1);
    expect(c.totpEnabledCount).toBe(1);
    expect(c.superAdminCount).toBe(1);
    expect(c.statCards.map((s) => s.value)).toEqual([25, '1 / 2', 1, 1]);
    expect(c.isLoading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
  });

  it('accepts wrapped, empty and failing responses', () => {
    api.get.mockReturnValue(of({ status: true, data: { content: [user('w')], totalElements: 1 } }));
    c.loadUsers();
    expect(c.users.map((u) => u.id)).toEqual(['w']);
    api.get.mockReturnValue(of({ status: true }));
    c.loadUsers();
    expect(c.users).toEqual([]);
    expect(c.total).toBe(0);
    api.get.mockReturnValue(of(null));
    c.loadUsers();
    expect(c.users).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadUsers();
    expect(c.hasError).toBe(true);
    expect(c.isLoading).toBe(false);
  });

  it('pages and resizes, ignoring invalid or same pages', () => {
    c.ngOnInit();
    api.get.mockClear();
    c.onPageChange(0);
    c.onPageChange(1);
    expect(api.get).not.toHaveBeenCalled();
    c.onPageChange(2);
    expect(api.get).toHaveBeenCalledWith('/admin/admin-users', { page: 1, size: 20 });
    c.onPageSizeChange(50);
    expect(c.page).toBe(1);
    expect(api.get).toHaveBeenLastCalledWith('/admin/admin-users', { page: 0, size: 50 });
  });

  it('only allows toggling status with the privilege', () => {
    expect(c.canToggleStatus).toBe(false);
    access.grant([ADMIN_USER_TOGGLE_STATUS_PRIVILEGE]);
    expect(c.canToggleStatus).toBe(true);
  });

  it('recognises the signed-in user', () => {
    expect(c.isSelf(user('me'))).toBe(true);
    expect(c.isSelf(user('u2'))).toBe(false);
  });

  it('formats roles with a translation or a prettified code', () => {
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { adminUsers: { roles: { MANAGER: 'Manager' } } });
    translate.use('en');
    expect(c.formatRole('MANAGER')).toBe('Manager');
    expect(c.formatRole('SOME_ROLE')).toBe('SOME ROLE');
    expect(c.formatRole(undefined as unknown as string)).toBe('');
  });

  it('formats dates through the timezone service', () => {
    expect(c.formatDate('2026-01-01')).toBe('mediumDate, shortTime');
    expect(c.formatDate(undefined)).toBe('adminShared.fields.none');
  });

  it('renders every column', () => {
    c.ngOnInit();
    const col = Object.fromEntries(c.columns.map((x) => [x.key, x]));
    const [a, b] = c.users;
    expect(col['user'].render!(a)).toBe('User me · me@x.com');
    expect(col['role'].render!(a)).toBe('SUPER ADMIN');
    expect(col['status'].render!(a)).toBe('adminUsers.status.active');
    expect(col['status'].render!(b)).toBe('adminUsers.status.inactive');
    expect(col['twoFa'].render!(a)).toBe('adminUsers.twoFa.enabled');
    expect(col['twoFa'].render!(b)).toBe('adminUsers.twoFa.notSetUp');
    expect(col['flags'].render!(a)).toBe('adminUsers.mustChangePassword · adminUsers.permsCount');
    expect(col['flags'].render!(b)).toBe('adminShared.fields.none');
    expect(col['flags'].render!({ ...b, permissions: undefined as unknown as string[] })).toBe('adminShared.fields.none');
    expect(col['lastLoginAt'].render!(a)).toBe('mediumDate, shortTime');
    expect(col['createdAt'].render!(b)).toBe('adminShared.fields.none');
  });

  it('opens the create dialog and reloads only when something was created', () => {
    c.ngOnInit();
    api.get.mockClear();
    c.openCreateDialog();
    expect(matDialog.open).toHaveBeenCalledWith(AdminUserDialog, expect.objectContaining({ data: null }));
    closed.next(null);
    expect(api.get).not.toHaveBeenCalled();
    closed.next(true);
    expect(api.get).toHaveBeenCalledTimes(1);
  });

  it('edits a user from the fetched detail', () => {
    c.ngOnInit();
    const detail = user('u2');
    api.get.mockReturnValue(of(detail));
    c.editUser(list[1]);
    expect(api.get).toHaveBeenLastCalledWith('/admin/admin-users/u2');
    expect(matDialog.open).toHaveBeenCalledWith(AdminUserDialog, expect.objectContaining({ data: detail }));
    api.get.mockClear();
    closed.next(false);
    expect(api.get).not.toHaveBeenCalled();
    closed.next(true);
    expect(api.get).toHaveBeenCalledTimes(1);
  });

  it('reports a failed detail load', () => {
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'denied' } })));
    c.editUser(list[1]);
    expect(notify.error).toHaveBeenCalledWith('denied');
    api.get.mockReturnValue(throwError(() => null));
    c.editUser(list[1]);
    expect(notify.error).toHaveBeenLastCalledWith('adminUsers.messages.loadDetailsFailed');
    expect(matDialog.open).not.toHaveBeenCalled();
  });

  it('toggles status of another user but never of self', () => {
    c.toggleActive(user('me'));
    expect(api.post).not.toHaveBeenCalled();
    c.toggleActive(user('u2', { active: false }));
    expect(api.post).toHaveBeenCalledWith('/admin/admin-users/u2/toggle-status');
    expect(notify.success).toHaveBeenCalledWith('adminUsers.messages.userActivated');
    expect(c.togglingId).toBeNull();
    c.toggleActive(user('u3', { active: true }));
    expect(notify.success).toHaveBeenLastCalledWith('adminUsers.messages.userDeactivated');
  });

  it('reports toggle failures', () => {
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'locked' } })));
    c.toggleActive(user('u2'));
    expect(notify.error).toHaveBeenCalledWith('locked');
    expect(c.togglingId).toBeNull();
    api.post.mockReturnValue(throwError(() => undefined));
    c.toggleActive(user('u2'));
    expect(notify.error).toHaveBeenLastCalledWith('adminUsers.messages.updateFailed');
  });

  it('removes a user after confirmation, but not self or when declined', () => {
    c.removeUser(user('me'));
    expect(appDialog.confirm).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(false));
    c.removeUser(user('u2'));
    expect(api.delete).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.removeUser(user('u2'));
    expect(api.delete).toHaveBeenCalledWith('/admin/admin-users/u2');
    expect(notify.success).toHaveBeenCalledWith('adminUsers.messages.userRemoved');
    expect(c.removingId).toBeNull();
  });

  it('reports remove failures', () => {
    api.delete.mockReturnValue(throwError(() => ({ error: { detail: 'in use' } })));
    c.removeUser(user('u2'));
    expect(notify.error).toHaveBeenCalledWith('in use');
    expect(c.removingId).toBeNull();
    api.delete.mockReturnValue(throwError(() => undefined));
    c.removeUser(user('u2'));
    expect(notify.error).toHaveBeenLastCalledWith('adminUsers.messages.removeFailed');
  });
});

describe('AdminUserDialog', () => {
  const api = { post: vi.fn(), put: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  let ref: { close: ReturnType<typeof vi.fn>; disableClose: boolean; backdropClick: () => Subject<void>; keydownEvents: () => Subject<{ key: string }> };
  let backdrop: Subject<void>;
  let keys: Subject<{ key: string }>;
  let fixture: ComponentFixture<AdminUserDialog>;
  let c: AdminUserDialog;

  const setup = async (data: AdminUserRecord | null) => {
    backdrop = new Subject<void>();
    keys = new Subject<{ key: string }>();
    ref = { close: vi.fn(), disableClose: false, backdropClick: () => backdrop, keydownEvents: () => keys };
    await TestBed.configureTestingModule({
      declarations: [AdminUserDialog],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: AppDialogService, useValue: appDialog },
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub([]) },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AdminUserDialog);
    c = fixture.componentInstance;
    c.ngOnInit();
  };

  const fillCreate = () => {
    c.form.patchValue({ fullName: 'New Person', email: 'n@x.com', password: 'a-long-password-1', role: 'SUPPORT', phone: '+919876543210' });
  };

  beforeEach(() => {
    api.post.mockReset().mockReturnValue(of({}));
    api.put.mockReset().mockReturnValue(of({}));
    notify.success.mockReset();
    notify.error.mockReset();
    appDialog.confirm.mockReset().mockReturnValue(of(true));
  });

  afterEach(() => c.ngOnDestroy());

  it('starts empty in create mode and intercepts dialog closing', async () => {
    await setup(null);
    expect(c.isEdit).toBe(false);
    expect(c.hasChanges).toBe(false);
    expect(ref.disableClose).toBe(true);
    backdrop.next();
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('assigns default permissions when the role changes and toggles single ones', async () => {
    await setup(null);
    c.form.patchValue({ role: 'SUPPORT' });
    expect(c.selectedPermissions).toEqual(['view_all_rides', 'resolve_disputes', 'send_notifications', 'view_train_ops']);
    c.form.patchValue({ role: '' });
    expect(c.selectedPermissions).toEqual([]);
    c.form.patchValue({ role: 'UNKNOWN' });
    expect(c.selectedPermissions).toEqual([]);
    c.togglePermission('manage_fares');
    expect(c.isPermissionSelected('manage_fares')).toBe(true);
    c.togglePermission('manage_fares');
    expect(c.isPermissionSelected('manage_fares')).toBe(false);
    c.togglePermissions();
    expect(c.showPermissions).toBe(true);
  });

  it('prefills edit mode with lower-cased permissions and a disabled email', async () => {
    await setup(user('u1', { permissions: ['APPROVE_DRIVERS'] }));
    expect(c.isEdit).toBe(true);
    expect(c.form.get('email')!.disabled).toBe(true);
    expect(c.selectedPermissions).toEqual(['approve_drivers']);
    expect(c.hasChanges).toBe(false);
    c.form.patchValue({ fullName: 'Changed' });
    expect(c.hasChanges).toBe(true);
  });

  it('tolerates an edit record without permissions', async () => {
    await setup({ ...user('u1'), permissions: undefined as unknown as string[] });
    expect(c.selectedPermissions).toEqual([]);
  });

  it('does not submit an invalid form and marks it touched', async () => {
    await setup(null);
    c.submit();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.hasError('fullName', 'required')).toBe(true);
    expect(c.hasError('nope', 'required')).toBe(false);
  });

  it('creates a user with an upper-cased permission list', async () => {
    await setup(null);
    fillCreate();
    c.submit();
    expect(api.post).toHaveBeenCalledWith('/admin/admin-users', {
      fullName: 'New Person', email: 'n@x.com', role: 'SUPPORT',
      permissions: ['VIEW_ALL_RIDES', 'RESOLVE_DISPUTES', 'SEND_NOTIFICATIONS', 'VIEW_TRAIN_OPS'],
      hashedPassword: 'a-long-password-1', phone: '+919876543210',
    });
    expect(notify.success).toHaveBeenCalledWith('adminUsers.dialog.created');
    expect(ref.close).toHaveBeenCalledWith(true);
    expect(c.isSubmitting).toBe(false);
  });

  it('updates a user without password or phone', async () => {
    await setup(user('u1', { permissions: ['A_B'] }));
    c.form.patchValue({ fullName: 'Renamed' });
    c.submit();
    expect(api.put).toHaveBeenCalledWith('/admin/admin-users/u1', { fullName: 'Renamed', email: 'u1@x.com', role: 'MANAGER', permissions: ['A_B'] });
    expect(notify.success).toHaveBeenCalledWith('adminUsers.dialog.updated');
  });

  it('reports create and update failures', async () => {
    await setup(null);
    fillCreate();
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'dup' } })));
    c.submit();
    expect(notify.error).toHaveBeenCalledWith('dup');
    expect(c.isSubmitting).toBe(false);
    api.post.mockReturnValue(throwError(() => ({})));
    c.submit();
    expect(notify.error).toHaveBeenLastCalledWith('adminUsers.dialog.createFailed');
    expect(ref.close).not.toHaveBeenCalled();
  });

  it('reports update failure text', async () => {
    await setup(user('u1'));
    api.put.mockReturnValue(throwError(() => ({})));
    c.submit();
    expect(notify.error).toHaveBeenCalledWith('adminUsers.dialog.updateFailed');
  });

  it('asks before discarding changes and honours the answer', async () => {
    await setup(null);
    fillCreate();
    appDialog.confirm.mockReturnValue(of(false));
    c.cancel();
    expect(appDialog.confirm).toHaveBeenCalled();
    expect(ref.close).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    keys.next({ key: 'Enter' });
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    keys.next({ key: 'Escape' });
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('does not stack a second discard prompt while one is open', async () => {
    await setup(null);
    fillCreate();
    const pending = new Subject<boolean>();
    appDialog.confirm.mockReturnValue(pending);
    c.cancel();
    c.cancel();
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    pending.next(true);
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('warns on page unload only when there are unsaved changes', async () => {
    await setup(null);
    const event = { preventDefault: vi.fn(), returnValue: 'x' } as unknown as BeforeUnloadEvent;
    c.beforeUnload(event);
    expect(event.preventDefault).not.toHaveBeenCalled();
    fillCreate();
    c.beforeUnload(event);
    expect(event.preventDefault).toHaveBeenCalled();
    expect(event.returnValue).toBe('');
  });
});
