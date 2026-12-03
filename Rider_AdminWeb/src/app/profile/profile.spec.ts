import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { partial } from '../../testing/component-test.helpers';
import { User } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AuthService } from '../shared/services/auth-service';
import { ThemeService } from '../shared/services/theme-service';
import { ToastService } from '../shared/services/toast-service';
import { PERMISSION_LABEL_KEYS, THEME_OPTIONS } from './profile.constants';
import { Profile } from './profile';

const user = (over: Partial<User> = {}): User =>
  partial<User>({ id: 'u1', email: 'asha@x.com', name: 'Asha', role: 'MANAGER', totpEnabled: false, mustChangePassword: false, ...over });

describe('Profile', () => {
  const auth = { currentUser: null as User | null };
  const api = { patch: vi.fn(), post: vi.fn(), get: vi.fn(), delete: vi.fn() };
  const toast = { add: vi.fn() };
  const theme = { currentTheme: 'dark', setTheme: vi.fn() };
  const tz = { formatLocale: vi.fn() };

  beforeEach(() => {
    auth.currentUser = user();
    Object.values(api).forEach((f) => f.mockReset());
    toast.add.mockReset();
    theme.currentTheme = 'dark';
    theme.setTheme.mockReset();
    tz.formatLocale.mockReset().mockImplementation((v: string) => `fmt:${v}`);
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: RouTimezoneService, useValue: tz }],
    });
  });
  afterEach(() => localStorage.clear());

  function create(): Profile {
    const c = TestBed.runInInjectionContext(
      () => new Profile(auth as unknown as AuthService, api as unknown as ApiService, toast as unknown as ToastService, theme as unknown as ThemeService, TestBed.inject(TranslateService)),
    );
    c.ngOnInit();
    return c;
  }

  it('builds the view model from the signed-in user', () => {
    const c = create();
    expect(c.userRoleKey).toBe('adminProfile.roles.manager');
    expect(c.memberSince).toBe(new Date().getFullYear().toString());
    expect(c.editDraft.name).toBe('Asha');
    expect(c.userInitial).toBe('A');
    expect(c.heroMetrics[0].value).toBe('MANAGER');
    expect(c.heroMetrics[1].valueKey).toBe('adminProfile.status.notEnabled');
    expect(c.profileDetails.find((d) => d.labelKey.endsWith('fullName'))?.value).toBe('Asha');
    expect(c.profileDetails.find((d) => d.labelKey.endsWith('password'))?.valueKey).toBe('adminProfile.details.upToDate');
    expect(c.activityEvents).toHaveLength(2);
    expect(c.loginStatusItems[2].valueKey).toBe('adminProfile.login.notConfigured');
    expect(c.loginStatusItems[3].valueKey).toBe('adminProfile.login.no');
    expect(c.accessPermissions).toHaveLength(Object.keys(PERMISSION_LABEL_KEYS).length);
    expect(c.accessPermissions.find((p) => p.labelKey.endsWith('manageRoles'))?.granted).toBe(false);
    expect(c.accessPermissions.find((p) => p.labelKey.endsWith('approveDrivers'))?.granted).toBe(true);
    expect(c.themeOptions.find((t) => t.active)?.id).toBe('dark');
  });

  it('reflects totp and forced password change, and grants super admin everything', () => {
    auth.currentUser = user({ role: 'SUPER_ADMIN', totpEnabled: true, mustChangePassword: true });
    const c = create();
    expect(c.heroMetrics[1].valueKey).toBe('adminProfile.status.enabled');
    expect(c.loginStatusItems[2].valueKey).toBe('adminProfile.login.totpAuthenticator');
    expect(c.loginStatusItems[3].valueKey).toBe('adminProfile.login.yesChangeOnLogin');
    expect(c.profileDetails.find((d) => d.labelKey.endsWith('password'))?.valueKey).toBe('adminProfile.details.changeRequired');
    expect(c.accessPermissions.every((p) => p.granted)).toBe(true);
  });

  it('copes with no user or an unknown role', () => {
    auth.currentUser = null;
    const c = create();
    expect(c.userRoleKey).toBeNull();
    expect(c.userInitial).toBe('A');
    expect(c.editDraft.name).toBe('');
    expect(c.heroMetrics[0].value).toBe('—');
    expect(c.accessPermissions.every((p) => !p.granted)).toBe(true);
    auth.currentUser = user({ name: '', role: 'MYSTERY' });
    const d = create();
    expect(d.userRoleKey).toBeNull();
    expect(d.userInitial).toBe('A');
  });

  it('toasts on avatar upload and removal', () => {
    const c = create();
    c.onAvatarUploaded();
    c.onAvatarRemoved();
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.photoUpdated', 3000);
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.photoRemoved', 3000);
  });

  it('toggles and cancels edit mode, resetting the draft', () => {
    const c = create();
    c.editDraft.name = 'changed';
    c.toggleEdit();
    expect(c.isEditing).toBe(true);
    expect(c.editDraft.name).toBe('Asha');
    c.editDraft.name = 'again';
    c.toggleEdit();
    expect(c.isEditing).toBe(false);
    expect(c.editDraft.name).toBe('again');
    c.isEditing = true;
    c.cancelEdit();
    expect(c.isEditing).toBe(false);
    expect(c.editDraft.name).toBe('Asha');
    c.closeTabs();
  });

  it('does not save a name shorter than three characters', () => {
    const c = create();
    c.editDraft.name = 'Al';
    c.saveProfile();
    c.editDraft.name = '';
    c.saveProfile();
    expect(api.patch).not.toHaveBeenCalled();
  });

  it('saves the name, updates local storage and the rebuilt view', () => {
    api.patch.mockReturnValue(of({ name: 'Ashwin' }));
    localStorage.setItem('user_data', JSON.stringify({ id: 'u1', name: 'Asha' }));
    const c = create();
    c.isEditing = true;
    c.editDraft.name = 'Ashwin';
    c.saveProfile();
    expect(api.patch).toHaveBeenCalledWith('/auth/profile', { name: 'Ashwin' });
    expect(JSON.parse(localStorage.getItem('user_data')!).name).toBe('Ashwin');
    expect(c.user?.name).toBe('Ashwin');
    expect(c.profileDetails.find((d) => d.labelKey.endsWith('fullName'))?.value).toBe('Ashwin');
    expect(c.isEditing).toBe(false);
    expect(c.isSavingProfile).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.profileUpdated', 4000);
  });

  it('saves even when stored user data is missing or corrupt', () => {
    api.patch.mockReturnValue(of({}));
    const c = create();
    c.editDraft.name = 'Ashwin';
    c.saveProfile();
    expect(localStorage.getItem('user_data')).toBeNull();
    localStorage.setItem('user_data', '{bad');
    c.saveProfile();
    expect(localStorage.getItem('user_data')).toBe('{bad');
    expect(toast.add).toHaveBeenCalledTimes(2);
    c.user = null;
    c.saveProfile();
    expect(c.user).toBeNull();
  });

  it.each([
    [{ error: { message: 'taken' } }, 'taken'],
    [{}, 'adminProfile.toast.profileUpdateFailed'],
  ])('reports a save failure %j', (err, expected) => {
    api.patch.mockReturnValue(throwError(() => err));
    const c = create();
    c.editDraft.name = 'Ashwin';
    c.saveProfile();
    expect(c.isSavingProfile).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('error', expected, 5000);
  });

  it('evaluates the password rules as the new password is typed', () => {
    const c = create();
    expect(c.allPasswordRulesPass).toBe(false);
    c.pwDraft.new = 'abc';
    c.onPasswordInput();
    expect(c.passwordRules.map((r) => r.valid)).toEqual([false, false, true, false, false]);
    expect(c.allPasswordRulesPass).toBe(false);
    c.pwDraft.new = 'Abcdef1!x';
    c.onPasswordInput();
    expect(c.allPasswordRulesPass).toBe(true);
  });

  it('does not change the password when it is weak or does not match', () => {
    const c = create();
    c.pwDraft = { current: 'old', new: 'Abcdef1!x', confirm: 'Abcdef1!x' };
    c.submitChangePassword();
    expect(api.post).not.toHaveBeenCalled();
    c.onPasswordInput();
    c.pwDraft.confirm = 'different';
    c.submitChangePassword();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('changes the password and clears the form', () => {
    api.post.mockReturnValue(of({}));
    const c = create();
    c.pwDraft = { current: 'old', new: 'Abcdef1!x', confirm: 'Abcdef1!x' };
    c.onPasswordInput();
    c.submitChangePassword();
    expect(api.post).toHaveBeenCalledWith('/v1/uam/identity/account/change-password', { requestObject: { oldPassword: 'old', newPassword: 'Abcdef1!x' } });
    expect(c.pwFeedback).toBe('adminProfile.password.updated');
    expect(c.pwFeedbackTone).toBe('success');
    expect(c.pwDraft).toEqual({ current: '', new: '', confirm: '' });
    expect(c.passwordRules).toEqual([]);
    expect(c.isChangingPassword).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.passwordChanged', 4000);
  });

  it.each([
    [{ error: { message: 'wrong current' } }, 'wrong current'],
    [{}, 'adminProfile.password.updateFailed'],
  ])('shows a password failure %j', (err, expected) => {
    api.post.mockReturnValue(throwError(() => err));
    const c = create();
    c.pwDraft = { current: 'old', new: 'Abcdef1!x', confirm: 'Abcdef1!x' };
    c.onPasswordInput();
    c.submitChangePassword();
    expect(c.pwFeedback).toBe(expected);
    expect(c.pwFeedbackTone).toBe('error');
    expect(c.isChangingPassword).toBe(false);
  });

  it('selects a valid theme and ignores an unknown one', () => {
    const c = create();
    c.selectTheme('nonsense');
    expect(theme.setTheme).not.toHaveBeenCalled();
    theme.currentTheme = 'ocean';
    c.selectTheme('ocean');
    expect(theme.setTheme).toHaveBeenCalledWith('ocean');
    expect(c.themeOptions.find((t) => t.active)?.id).toBe('ocean');
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.themeSwitched', 3000);
    expect(THEME_OPTIONS.some((t) => t.id === 'ocean')).toBe(true);
  });

  it('selects a valid theme id that has no option entry using the raw id as its name', () => {
    const c = create();
    c.themeOptions = [];
    c.selectTheme('rose');
    expect(theme.setTheme).toHaveBeenCalledWith('rose');
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.themeSwitched', 3000);
  });

  it('loads sessions with device icons and fallbacks', () => {
    api.get.mockReturnValue(of([
      { sessionId: 's1', device: 'Android Mobile', browser: 'Chrome', ip: '1.1.1.1', lastActiveAt: '2026-10-01', isCurrent: true },
      { id: 's2', device: 'iPad', lastActiveAt: null },
      { id: 's3', device: 'MacBook' },
      { id: 's4' },
    ]));
    const c = create();
    c.loadSessions();
    expect(api.get).toHaveBeenCalledWith('/auth/sessions');
    expect(c.sessionsLoading).toBe(false);
    expect(c.sessions.map((s) => s.sessionId)).toEqual(['s1', 's2', 's3', 's4']);
    expect(c.sessions.map((s) => s.deviceIcon)).toEqual(['bi-phone', 'bi-tablet', 'bi-laptop', 'bi-laptop']);
    expect(c.sessions[0]).toMatchObject({ browser: 'Chrome', ip: '1.1.1.1', lastActiveAt: 'fmt:2026-10-01', isCurrent: true });
    expect(c.sessions[1]).toMatchObject({ lastActiveAt: '—', ip: '—', isCurrent: false, browser: 'adminProfile.sessions.unknownBrowser' });
    expect(c.sessions[3].device).toBe('adminProfile.sessions.unknownDevice');
  });

  it('loads an empty list when the api returns nothing, and reports load failures', () => {
    api.get.mockReturnValue(of(null));
    const c = create();
    c.loadSessions();
    expect(c.sessions).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadSessions();
    expect(c.sessionsLoading).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('error', 'adminProfile.toast.sessionsLoadFailed', 4000);
  });

  it('revokes one session', () => {
    api.delete.mockReturnValue(of({}));
    const c = create();
    c.sessions = [
      { sessionId: 's1', isCurrent: true } as Profile['sessions'][number],
      { sessionId: 's2', isCurrent: false } as Profile['sessions'][number],
    ];
    c.revokeSession('s2');
    expect(api.delete).toHaveBeenCalledWith('/auth/sessions/s2');
    expect(c.sessions.map((s) => s.sessionId)).toEqual(['s1']);
    expect(c.revokingSessionId).toBeNull();
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.sessionRevoked', 3000);
  });

  it('reports a failed revoke and keeps the session', () => {
    api.delete.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.sessions = [{ sessionId: 's2', isCurrent: false } as Profile['sessions'][number]];
    c.revokeSession('s2');
    expect(c.sessions).toHaveLength(1);
    expect(c.revokingSessionId).toBeNull();
    expect(toast.add).toHaveBeenCalledWith('error', 'adminProfile.toast.sessionRevokeFailed', 4000);
  });

  it('signs out the other sessions and keeps the current one', () => {
    api.post.mockReturnValue(of({}));
    const c = create();
    c.sessions = [
      { sessionId: 's1', isCurrent: true } as Profile['sessions'][number],
      { sessionId: 's2', isCurrent: false } as Profile['sessions'][number],
    ];
    c.revokeOtherSessions();
    expect(api.post).toHaveBeenCalledWith('/auth/sessions/revoke-others');
    expect(c.sessions.map((s) => s.sessionId)).toEqual(['s1']);
    expect(c.revokeAllLoading).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('success', 'adminProfile.toast.othersSignedOut', 4000);
  });

  it('reports a failed sign-out of other sessions', () => {
    api.post.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.revokeOtherSessions();
    expect(c.revokeAllLoading).toBe(false);
    expect(toast.add).toHaveBeenCalledWith('error', 'adminProfile.toast.othersSignOutFailed', 4000);
  });
});
