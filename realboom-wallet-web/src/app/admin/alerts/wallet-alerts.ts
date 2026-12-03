import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { finalize, takeUntil } from 'rxjs/operators';
import { amountToText, requestAmount } from '../shared/wallet-amount.util';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletAlert, WalletAlertSettings } from '../shared/wallet.models';
import { ALERT_EMAIL_PATTERN, ALERT_RECIPIENTS_MAX, ALERT_STATUS_FILTERS } from './wallet-alerts.constants';

/**
 * Operational alerts of the organization (low agent float, large postings, failed ledger checks, undelivered events) and who
 * is told about them by email through the notification service. An alert is raised once; acknowledging it only marks it seen.
 */
@Component({
  selector: 'app-wallet-alerts',
  standalone: false,
  templateUrl: './wallet-alerts.html',
  styleUrl: './wallet-alerts.scss',
})
export class WalletAlerts implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();

  readonly statusFilters = ALERT_STATUS_FILTERS;
  readonly canAcknowledge = this.access.can(WALLET_PRIVILEGES.alertAcknowledgementUpdate);
  readonly canSeeSettings = this.access.can(WALLET_PRIVILEGES.alertSettingsRead);
  readonly canSaveSettings = this.access.can(WALLET_PRIVILEGES.alertSettingsUpdate);

  alerts: WalletAlert[] = [];
  open = 0;
  status = 'OPEN';
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;

  settings: WalletAlertSettings = { enabled: false, recipients: [], lowFloatThreshold: null, largeTransferThreshold: null };
  recipientsText = '';
  lowFloat = '';
  large = '';
  enabled = false;
  saving = false;
  settingsError = '';

  ngOnInit(): void {
    this.load();
    if (this.canSeeSettings) this.loadSettings();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.service
      .alerts(this.status)
      .pipe(finalize(() => (this.loading = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (list) => {
          this.alerts = list?.alerts ?? [];
          this.open = list?.open ?? 0;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => (this.errorMessage = this.errors.messageFor(e, 'adminWallet.alerts.loadError')),
      });
  }

  private loadSettings(): void {
    this.service.alertSettings().pipe(takeUntil(this.destroy$)).subscribe({
      next: (s) => this.applySettings(s),
      error: (e: unknown) => (this.settingsError = this.errors.messageFor(e, 'adminWallet.alerts.loadError')),
    });
  }

  private applySettings(s: WalletAlertSettings): void {
    this.settings = s;
    this.enabled = s.enabled;
    this.recipientsText = (s.recipients ?? []).join('\n');
    this.lowFloat = amountToText(s.lowFloatThreshold);
    this.large = amountToText(s.largeTransferThreshold);
  }

  /** Addresses typed one per line, or separated by commas or semicolons. */
  get recipients(): string[] {
    return this.recipientsText.split(/[\n,;]+/).map((e) => e.trim()).filter((e) => e.length > 0);
  }

  get invalidRecipient(): string | undefined {
    return this.recipients.find((e) => !ALERT_EMAIL_PATTERN.test(e));
  }

  get canSave(): boolean {
    return (
      this.canSaveSettings && !this.saving && !this.invalidRecipient && this.recipients.length <= ALERT_RECIPIENTS_MAX &&
      this.validAmount(this.lowFloat) && this.validAmount(this.large)
    );
  }

  private validAmount(value: string): boolean {
    const v = value.trim();
    return v === '' || (/^\d{1,16}(\.\d{1,2})?$/.test(v) && Number(v) > 0);
  }

  save(): void {
    if (!this.canSave) return;
    this.saving = true;
    this.service
      .saveAlertSettings({
        enabled: this.enabled,
        recipients: this.recipients,
        lowFloatThreshold: requestAmount(this.lowFloat),
        largeTransferThreshold: requestAmount(this.large),
      })
      .pipe(finalize(() => (this.saving = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (s) => {
          this.applySettings(s);
          this.notifier.success(this.translate.instant('adminWallet.alerts.saved'));
        },
        error: (e: unknown) => this.errors.notify(e, 'adminWallet.alerts.saveError'),
      });
  }

  acknowledge(alert: WalletAlert): void {
    this.service.acknowledgeAlert(alert.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant('adminWallet.alerts.ackDone'));
        this.load();
      },
      error: (e: unknown) => this.errors.notify(e, 'adminWallet.alerts.ackError'),
    });
  }

  trackById(_: number, a: WalletAlert): string {
    return a.id;
  }
}
