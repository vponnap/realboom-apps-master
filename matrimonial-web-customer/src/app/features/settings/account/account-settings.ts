import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import {
  ROU_PHONE_DEFAULT_COUNTRY,
  ROU_PHONE_FALLBACK_COUNTRY,
  rouReadSetting,
  ROU_THEME_CATALOG,
  RouAppDialogService,
  RouNotificationService,
  RouThemeId,
  RouThemeService,
  rouPhoneValidator,
} from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { AuthService } from '../../../core/services/auth.service';
import {
  DELETE_CONFIRM_WORD,
  NOTIFICATION_CHANNELS,
  NOTIFICATION_EVENTS,
  PHONE_CODE_PATTERN,
  SETTINGS_PATHS,
} from '../settings.constants';
import { AccountSelf, NotificationChannel, NotificationPreferences } from '../settings.models';
import { SettingsService } from '../settings.service';

/**
 * The member's settings: how they are verified, phone verification, how they want to be notified, and the
 * account-level actions (sign out everywhere, deactivate, delete). Partner preferences and blocked members have their own screens.
 */
@Component({
  selector: 'app-account-settings',
  templateUrl: './account-settings.html',
  styleUrl: './account-settings.scss',
  standalone: false,
})
export class AccountSettings implements OnInit {
  private readonly service = inject(SettingsService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly themeService = inject(RouThemeService);

  /** The colour themes the member can choose from, and the one in use. */
  readonly themes = ROU_THEME_CATALOG;

  get currentTheme(): RouThemeId {
    return this.themeService.currentTheme;
  }

  /** How many of the three checks (mobile, email, photo) are verified, for the banner. */
  get verifiedCount(): number {
    const a = this.account;
    return (a?.phoneVerified ? 1 : 0) + (a?.emailVerified ? 1 : 0) + (a?.photoVerified ? 1 : 0);
  }

  pickTheme(id: RouThemeId): void {
    this.themeService.setTheme(id);
  }

  /** Country a phone number without a country code is read in (the app default). */
  private readonly defaultPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (ISO alpha-2): a fixed value or one that follows the organization. */
  private get defaultPhoneCountry(): string {
    return rouReadSetting(this.defaultPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }

  readonly paths = SETTINGS_PATHS;
  readonly channels = NOTIFICATION_CHANNELS;
  readonly events = NOTIFICATION_EVENTS;

  /** Icon of each notification event, so the rows are easy to tell apart. */
  private readonly eventIcons: Record<string, string> = {
    newInterestChannel: 'bi-heart',
    interestAcceptedChannel: 'bi-check-circle',
    newMatchChannel: 'bi-stars',
    newMessageChannel: 'bi-chat-dots',
  };

  eventIcon(key: string): string {
    return this.eventIcons[key] ?? 'bi-bell';
  }

  /** First letter of the e-mail, for the account avatar. */
  get initial(): string {
    return (this.account?.email ?? '?').charAt(0).toUpperCase();
  }

  /** Share of the three checks done, for the progress bar (0-100). */
  get verifiedPercent(): number {
    return Math.round((this.verifiedCount / 3) * 100);
  }

  readonly phoneForm = this.fb.nonNullable.group({
    phone: ['', [Validators.required, rouPhoneValidator(this.defaultPhoneCountry)]],
    code: [''],
  });
  readonly preferenceForm = this.fb.nonNullable.group({
    newInterestChannel: this.fb.nonNullable.control<NotificationChannel>('PUSH'),
    interestAcceptedChannel: this.fb.nonNullable.control<NotificationChannel>('PUSH'),
    newMatchChannel: this.fb.nonNullable.control<NotificationChannel>('PUSH'),
    newMessageChannel: this.fb.nonNullable.control<NotificationChannel>('PUSH'),
  });

  account: AccountSelf | null = null;
  loading = true;
  failed = false;
  /** True once a code was sent: the form then asks for it. */
  codeSent = false;
  phoneBusy = false;
  savingPreferences = false;
  busyAction: 'logout' | 'deactivate' | 'delete' | null = null;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .account()
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (account) => {
          this.account = account;
          if (account.phoneNumber) this.phoneForm.controls.phone.setValue(account.phoneNumber);
        },
        error: () => (this.failed = true),
      });
    this.service.notificationPreferences().subscribe({
      next: (preferences) => {
        this.preferenceForm.reset(preferences);
        this.cdr.markForCheck();
      },
      error: () => undefined,
    });
  }

  sendCode(): void {
    const phone = this.phoneForm.controls.phone;
    if (this.phoneBusy) return;
    if (phone.invalid) {
      phone.markAsTouched();
      return;
    }
    this.phoneBusy = true;
    this.service
      .sendPhoneCode(phone.value.trim())
      .pipe(finalize(() => { this.phoneBusy = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.codeSent = true;
          // The number is locked while its code is pending (the control keeps its value for a resend).
          phone.disable();
          this.phoneForm.controls.code.setValidators([Validators.required, Validators.pattern(PHONE_CODE_PATTERN)]);
          this.phoneForm.controls.code.updateValueAndValidity();
          this.toast.info(this.translate.instant('customerApp.settings.phone.sent'));
        },
        error: () => this.toast.error(this.translate.instant('customerApp.settings.phone.errors.send')),
      });
  }

  verifyCode(): void {
    const code = this.phoneForm.controls.code;
    if (this.phoneBusy) return;
    if (code.invalid) {
      code.markAsTouched();
      return;
    }
    this.phoneBusy = true;
    this.service
      .verifyPhone(code.value)
      .pipe(finalize(() => { this.phoneBusy = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.codeSent = false;
          this.phoneForm.controls.phone.enable();
          code.reset('');
          this.toast.success(this.translate.instant('customerApp.settings.phone.verified'));
          this.load();
        },
        error: () => this.toast.error(this.translate.instant('customerApp.settings.phone.errors.verify')),
      });
  }

  savePreferences(): void {
    if (this.savingPreferences) return;
    this.savingPreferences = true;
    this.service
      .saveNotificationPreferences(this.preferenceForm.getRawValue() as NotificationPreferences)
      .pipe(finalize(() => { this.savingPreferences = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => this.toast.success(this.translate.instant('customerApp.settings.notifications.saved')),
        error: () => this.toast.error(this.translate.instant('customerApp.settings.notifications.errors.save')),
      });
  }

  logoutEverywhere(): void {
    this.confirmThen('logout', 'customerApp.settings.security.logoutAll', 'bi-box-arrow-right', 'warning', this.service.logoutEverywhere());
  }

  deactivate(): void {
    this.confirmThen('deactivate', 'customerApp.settings.security.deactivate', 'bi-pause-circle', 'warning', this.service.deactivate());
  }

  /** Deleting cannot be undone, so the member must type the confirmation word. */
  deleteAccount(): void {
    this.dialog
      .prompt({
        title: this.translate.instant('customerApp.settings.security.deleteTitle'),
        message: this.translate.instant('customerApp.settings.security.deleteMessage', { word: DELETE_CONFIRM_WORD }),
        icon: 'bi-trash',
        variant: 'danger',
        confirmText: this.translate.instant('customerApp.settings.security.delete'),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
        field: { key: 'word', label: this.translate.instant('customerApp.settings.security.deleteField', { word: DELETE_CONFIRM_WORD }), type: 'text', required: true },
      })
      .subscribe((typed) => {
        if (typed === null) return;
        if (typed.trim() !== DELETE_CONFIRM_WORD) {
          this.toast.error(this.translate.instant('customerApp.settings.security.deleteMismatch', { word: DELETE_CONFIRM_WORD }));
          return;
        }
        this.run('delete', this.service.deleteAccount());
      });
  }

  private confirmThen(action: 'logout' | 'deactivate', keyBase: string, icon: string, variant: 'warning' | 'danger', call: Observable<void>): void {
    this.dialog
      .confirm({
        title: this.translate.instant(`${keyBase}Title`),
        message: this.translate.instant(`${keyBase}Message`),
        icon,
        variant,
        confirmText: this.translate.instant(keyBase),
        cancelText: this.translate.instant('customerApp.shared.appDialog.defaultCancel'),
      })
      .subscribe((confirmed) => {
        if (confirmed) this.run(action, call);
      });
  }

  /** Runs the action; on success the member is signed out here too (their session no longer exists, or should not continue). */
  private run(action: 'logout' | 'deactivate' | 'delete', call: Observable<void>): void {
    this.busyAction = action;
    call.pipe(finalize(() => { this.busyAction = null; this.cdr.markForCheck(); })).subscribe({
      next: () => {
        this.auth.logout();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.settings.security.errors.action')),
    });
  }
}
