import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { filter, finalize, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletPeriodClose } from '../shared/wallet.models';
import { PERIOD_NOTE_MAX, latestClosableDay } from './wallet-period-close.helpers';

/**
 * Closing the books up to a finished day. The summary of what was posted since the last close is kept, and the postings in
 * the closed period can no longer be reversed. Periods are closed in order; the service refuses a day that is not over.
 */
@Component({
  selector: 'app-wallet-period-close',
  standalone: false,
  templateUrl: './wallet-period-close.html',
  styleUrl: './wallet-period-close.scss',
})
export class WalletPeriodCloseScreen implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();

  readonly noteMax = PERIOD_NOTE_MAX;
  readonly canClose = this.access.can(WALLET_PRIVILEGES.periodCloseCreate);
  readonly maxDay = latestClosableDay(new Date());

  closes: WalletPeriodClose[] = [];
  periodEnd = '';
  note = '';
  expanded = new Set<string>();
  loading = false;
  closing = false;
  errorMessage = '';

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.service
      .periodCloses()
      .pipe(finalize(() => (this.loading = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (list) => {
          this.closes = list ?? [];
          if (!this.periodEnd) this.periodEnd = this.maxDay;
        },
        error: (e: unknown) => (this.errorMessage = this.errors.messageFor(e, 'adminWallet.periodClose.loadError')),
      });
  }

  get canSubmit(): boolean {
    return this.canClose && !this.closing && /^\d{4}-\d{2}-\d{2}$/.test(this.periodEnd) && this.periodEnd <= this.maxDay;
  }

  submit(): void {
    if (!this.canSubmit) return;
    this.confirmDialog
      .confirm({
        titleKey: 'adminWallet.periodClose.confirmTitle',
        messageKey: 'adminWallet.periodClose.confirmMessage',
        params: { day: this.periodEnd },
        icon: 'bi-lock',
      })
      .pipe(
        filter((ok) => ok),
        switchMap(() => {
          this.closing = true;
          return this.service.closePeriod({ periodEnd: this.periodEnd, note: this.note.trim() });
        }),
        finalize(() => (this.closing = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: () => {
          this.notifier.success(this.translate.instant('adminWallet.periodClose.done', { day: this.periodEnd }));
          this.note = '';
          this.periodEnd = this.maxDay;
          this.load();
        },
        error: (e: unknown) => this.errors.notify(e, 'adminWallet.periodClose.closeError'),
      });
  }

  toggle(close: WalletPeriodClose): void {
    if (this.expanded.has(close.id)) this.expanded.delete(close.id);
    else this.expanded.add(close.id);
  }

  trackById(_: number, c: WalletPeriodClose): string {
    return c.id;
  }
}
