import { Component, OnInit, inject } from '@angular/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { AuthService } from '../shared/services/auth-service';
import { ApiService } from '../shared/services/api-service';
import { AdminAuthEndpoints } from '../shared/api-endpoints';
import { ToastService } from '../shared/services/toast-service';
import { ThemeService } from '../shared/services/theme-service';
import { User } from '../shared/models/models';
import { TranslateService } from '@ngx-translate/core';
import { PERMISSION_LABEL_KEYS, PERMISSION_MAP, ROLE_LABEL_KEYS, THEME_OPTIONS, ThemeOption, VALID_THEME_IDS } from './profile.constants';

interface LabelValue { labelKey: string; value?: string; valueKey?: string; noteKey?: string; }
interface AccessPerm  { labelKey: string; granted: boolean; }
interface ActivityEvent { icon: string; color: string; titleKey: string; descKey: string; timeKey: string; }
interface PasswordRule  { labelKey: string; valid: boolean; }
interface Session {
  sessionId: string; device: string; browser: string; ip: string;
  lastActiveAt: string; isCurrent: boolean; deviceIcon: string;
}

@Component({
  selector: 'app-profile',
  templateUrl: './profile.html',
  styleUrls: ['./profile.scss'],
  standalone: false,
})
export class Profile implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);

  user: User | null = null;
  userRoleKey: string | null = null;

  heroMetrics: LabelValue[] = [];
  accessPermissions: AccessPerm[] = [];
  profileDetails: LabelValue[] = [];
  activityEvents: ActivityEvent[] = [];
  loginStatusItems: LabelValue[] = [];

  // Avatar

  // Edit state
  isEditing = false;
  isSavingProfile = false;
  editDraft = { name: '' };

  // Change password
  showCurrent = false;
  showNew = false;
  showConfirm = false;
  isChangingPassword = false;
  pwDraft = { current: '', new: '', confirm: '' };
  pwFeedback = '';
  pwFeedbackTone: 'success' | 'error' = 'success';
  passwordRules: PasswordRule[] = [];

  // Theme
  themeOptions: ThemeOption[] = THEME_OPTIONS.map(t => ({ ...t }));

  // Sessions
  sessions: Session[] = [];
  sessionsLoading = false;
  revokeAllLoading = false;
  revokingSessionId: string | null = null;

  memberSince = '';

  constructor(
    public auth: AuthService,
    private api: ApiService,
    private toast: ToastService,
    public theme: ThemeService,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.user = this.auth.currentUser;
    this.userRoleKey = ROLE_LABEL_KEYS[this.user?.role ?? ''] ?? null;
    this.memberSince = new Date().getFullYear().toString();
    this.editDraft.name = this.user?.name || '';
    this.buildHeroMetrics();
    this.buildAccessPermissions();
    this.buildProfileDetails();
    this.buildActivityEvents();
    this.buildLoginStatusItems();
    this.syncThemeOptions();
  }

  get userInitial(): string {
    const n = this.user?.name || this.user?.email || 'A';
    return n.charAt(0).toUpperCase();
  }

  get allPasswordRulesPass(): boolean {
    return this.passwordRules.length > 0 && this.passwordRules.every(r => r.valid);
  }

  // ── Hero metrics ───────────────────────────────────────────────────────
  private buildHeroMetrics(): void {
    const p = 'adminProfile.hero.';
    const totp = !!this.user?.totpEnabled;
    this.heroMetrics = [
      {
        labelKey: p + 'role',
        valueKey: this.userRoleKey ?? undefined,
        value: this.user?.role || '—',
        noteKey: p + 'roleNote',
      },
      {
        labelKey: p + 'twoFaStatus',
        valueKey: totp ? 'adminProfile.status.enabled' : 'adminProfile.status.notEnabled',
        noteKey: totp ? p + 'accountProtected' : p + 'enableForSecurity',
      },
      {
        labelKey: p + 'account',
        valueKey: 'adminProfile.status.active',
        noteKey: p + 'accountNote',
      },
    ];
  }

  // ── Access permissions list ─────────────────────────────────────────────
  private buildAccessPermissions(): void {
    const role = this.user?.role ?? '';
    this.accessPermissions = Object.entries(PERMISSION_LABEL_KEYS).map(([key, labelKey]) => ({
      labelKey,
      granted: PERMISSION_MAP[key]?.includes(role) ?? false,
    }));
  }

  // ── Profile detail rows ────────────────────────────────────────────────
  private buildProfileDetails(): void {
    const p = 'adminProfile.details.';
    const totp = !!this.user?.totpEnabled;
    this.profileDetails = [
      { labelKey: p + 'fullName', value: this.user?.name || '—' },
      { labelKey: p + 'email', value: this.user?.email || '—' },
      { labelKey: p + 'role', valueKey: this.userRoleKey ?? undefined, value: this.user?.role || '—' },
      { labelKey: p + 'userId', value: this.user?.id || '—' },
      { labelKey: p + 'twoFa', valueKey: totp ? 'adminProfile.status.enabled' : 'adminProfile.status.notEnabled' },
      { labelKey: p + 'password', valueKey: this.user?.mustChangePassword ? 'adminProfile.details.changeRequired' : 'adminProfile.details.upToDate' },
    ];
  }

  // ── Activity (static for now) ──────────────────────────────────────────
  private buildActivityEvents(): void {
    const p = 'adminProfile.activity.';
    this.activityEvents = [
      { icon: 'bi-box-arrow-in-right', color: 'icon-blue',  titleKey: p + 'signedIn', descKey: p + 'signedInDesc', timeKey: p + 'justNow' },
      { icon: 'bi-shield-check',       color: 'icon-green', titleKey: p + 'sessionStarted', descKey: p + 'sessionStartedDesc', timeKey: p + 'justNow' },
    ];
  }

  // ── Login status ───────────────────────────────────────────────────────
  private buildLoginStatusItems(): void {
    const p = 'adminProfile.login.';
    this.loginStatusItems = [
      { labelKey: p + 'accountId', value: this.user?.id || '—' },
      { labelKey: p + 'role', valueKey: this.userRoleKey ?? undefined, value: '—' },
      { labelKey: p + 'twoFaMethod', valueKey: this.user?.totpEnabled ? p + 'totpAuthenticator' : p + 'notConfigured' },
      { labelKey: p + 'forcePwReset', valueKey: this.user?.mustChangePassword ? p + 'yesChangeOnLogin' : p + 'no' },
    ];
  }

  // ── Profile photo (uploaded to Rider_DMS by <rou-doc-upload>) ─────────────
  onAvatarUploaded(): void {
    this.toast.add('success', this.translate.instant('adminProfile.toast.photoUpdated'), 3000);
  }

  onAvatarRemoved(): void {
    this.toast.add('success', this.translate.instant('adminProfile.toast.photoRemoved'), 3000);
  }

  // ── Edit profile ───────────────────────────────────────────────────────
  toggleEdit(): void {
    this.isEditing = !this.isEditing;
    if (this.isEditing) this.editDraft.name = this.user?.name || '';
  }

  cancelEdit(): void {
    this.isEditing = false;
    this.editDraft.name = this.user?.name || '';
  }

  saveProfile(): void {
    if (!this.editDraft.name || this.editDraft.name.length < 3) return;
    this.isSavingProfile = true;
    this.api.patch<{ name: string }>('/auth/profile', { name: this.editDraft.name }).subscribe({
      next: () => {
        const raw = localStorage.getItem('user_data');
        if (raw) {
          try {
            const u = JSON.parse(raw);
            u.name = this.editDraft.name;
            localStorage.setItem('user_data', JSON.stringify(u));
          } catch { /* ignore */ }
        }
        if (this.user) this.user = { ...this.user, name: this.editDraft.name };
        this.buildProfileDetails();
        this.buildHeroMetrics();
        this.isEditing = false;
        this.isSavingProfile = false;
        this.toast.add('success', this.translate.instant('adminProfile.toast.profileUpdated'), 4000);
      },
      error: (err) => {
        this.isSavingProfile = false;
        this.toast.add('error', err?.error?.message || this.translate.instant('adminProfile.toast.profileUpdateFailed'), 5000);
      },
    });
  }

  // ── Change password ────────────────────────────────────────────────────
  onPasswordInput(): void {
    const pw = this.pwDraft.new;
    const p = 'adminProfile.password.rules.';
    this.passwordRules = [
      { labelKey: p + 'minLength', valid: pw.length >= 8 },
      { labelKey: p + 'uppercase', valid: /[A-Z]/.test(pw) },
      { labelKey: p + 'lowercase', valid: /[a-z]/.test(pw) },
      { labelKey: p + 'number', valid: /[0-9]/.test(pw) },
      { labelKey: p + 'special', valid: /[^A-Za-z0-9]/.test(pw) },
    ];
  }

  submitChangePassword(): void {
    if (this.pwDraft.new !== this.pwDraft.confirm || !this.allPasswordRulesPass) return;
    this.isChangingPassword = true;
    this.pwFeedback = '';
    this.api.post(AdminAuthEndpoints.changePassword(), {
      requestObject: { oldPassword: this.pwDraft.current, newPassword: this.pwDraft.new },
    }).subscribe({
      next: () => {
        this.isChangingPassword = false;
        this.pwFeedback = this.translate.instant('adminProfile.password.updated');
        this.pwFeedbackTone = 'success';
        this.pwDraft = { current: '', new: '', confirm: '' };
        this.passwordRules = [];
        this.toast.add('success', this.translate.instant('adminProfile.toast.passwordChanged'), 4000);
      },
      error: (err) => {
        this.isChangingPassword = false;
        this.pwFeedback = err?.error?.message || this.translate.instant('adminProfile.password.updateFailed');
        this.pwFeedbackTone = 'error';
      },
    });
  }

  // ── Theme ──────────────────────────────────────────────────────────────
  private syncThemeOptions(): void {
    const current = this.theme.currentTheme;
    this.themeOptions = this.themeOptions.map(t => ({ ...t, active: t.id === current }));
  }

  selectTheme(id: string): void {
    if (!VALID_THEME_IDS.includes(id)) return;
    this.theme.setTheme(id as import('../shared/services/theme-service').ThemeId);
    this.syncThemeOptions();
    const nameKey = this.themeOptions.find(t => t.id === id)?.nameKey;
    const name = nameKey ? this.translate.instant(nameKey) : id;
    this.toast.add('success', this.translate.instant('adminProfile.toast.themeSwitched', { name }), 3000);
  }

  // ── Sessions ───────────────────────────────────────────────────────────
  loadSessions(): void {
    this.sessionsLoading = true;
    this.api.get<any[]>('/auth/sessions').subscribe({
      next: (data) => {
        this.sessions = (data || []).map(s => ({
          sessionId:    s.sessionId || s.id,
          device:       s.device || this.translate.instant('adminProfile.sessions.unknownDevice'),
          browser:      s.browser || this.translate.instant('adminProfile.sessions.unknownBrowser'),
          ip:           s.ip || '—',
          lastActiveAt: s.lastActiveAt ? this.rouTimezone.formatLocale(s.lastActiveAt, 'datetime') : '—',
          isCurrent:    !!s.isCurrent,
          deviceIcon:   this.resolveDeviceIcon(s.device),
        }));
        this.sessionsLoading = false;
      },
      error: () => {
        this.sessionsLoading = false;
        this.toast.add('error', this.translate.instant('adminProfile.toast.sessionsLoadFailed'), 4000);
      },
    });
  }

  revokeSession(sessionId: string): void {
    this.revokingSessionId = sessionId;
    this.api.delete(`/auth/sessions/${sessionId}`).subscribe({
      next: () => {
        this.sessions = this.sessions.filter(s => s.sessionId !== sessionId);
        this.revokingSessionId = null;
        this.toast.add('success', this.translate.instant('adminProfile.toast.sessionRevoked'), 3000);
      },
      error: () => {
        this.revokingSessionId = null;
        this.toast.add('error', this.translate.instant('adminProfile.toast.sessionRevokeFailed'), 4000);
      },
    });
  }

  revokeOtherSessions(): void {
    this.revokeAllLoading = true;
    this.api.post('/auth/sessions/revoke-others').subscribe({
      next: () => {
        this.sessions = this.sessions.filter(s => s.isCurrent);
        this.revokeAllLoading = false;
        this.toast.add('success', this.translate.instant('adminProfile.toast.othersSignedOut'), 4000);
      },
      error: () => {
        this.revokeAllLoading = false;
        this.toast.add('error', this.translate.instant('adminProfile.toast.othersSignOutFailed'), 4000);
      },
    });
  }

  closeTabs(): void { /* no-op for routerLink */ }

  private resolveDeviceIcon(device?: string): string {
    if (!device) return 'bi-laptop';
    const d = device.toLowerCase();
    if (d.includes('mobile') || d.includes('phone') || d.includes('android') || d.includes('ios')) return 'bi-phone';
    if (d.includes('tablet') || d.includes('ipad')) return 'bi-tablet';
    return 'bi-laptop';
  }
}
