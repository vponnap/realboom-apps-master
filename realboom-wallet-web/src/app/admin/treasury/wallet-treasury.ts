import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { filter, finalize, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { formatMoney } from '../../shared/utils/money.util';
import { IdempotencyKeyHolder } from '../shared/wallet-idempotency';
import { requestAmount } from '../shared/wallet-amount.util';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletApp, WalletTreasury } from '../shared/wallet.models';
import { TREASURY_AMOUNT_PATTERN, TREASURY_DIRECTIONS, TREASURY_NOTE_MAX } from './wallet-treasury.constants';

/**
 * The organization's issuing budget per app. An app with a budget is limited: grants spend from it and are refused when it runs
 * out. An app with no budget is not limited. The people who may allocate decide how much; this screen shows what is left.
 */
@Component({
  selector: 'app-wallet-treasury',
  standalone: false,
  templateUrl: './wallet-treasury.html',
  styleUrl: './wallet-treasury.scss',
})
export class WalletTreasuryScreen implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly key = new IdempotencyKeyHolder();

  readonly directions = TREASURY_DIRECTIONS;
  readonly noteMax = TREASURY_NOTE_MAX;
  readonly canAllocate = this.access.can(WALLET_PRIVILEGES.treasuryAllocationCreate);

  treasury: WalletTreasury = { budgets: [], movements: [] };
  apps: WalletApp[] = [];
  appCode = '';
  direction = 'ADD';
  amount = '';
  note = '';
  loading = false;
  saving = false;
  errorMessage = '';

  ngOnInit(): void {
    this.load();
    if (this.canAllocate) {
      this.service.apps().pipe(takeUntil(this.destroy$)).subscribe({
        next: (apps) => {
          this.apps = (apps ?? []).filter((a) => a.enabled && a.canIssue);
          if (!this.appCode && this.apps.length === 1) this.appCode = this.apps[0].appCode;
        },
        error: () => undefined,
      });
    }
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.service
      .treasury()
      .pipe(finalize(() => (this.loading = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (t) => (this.treasury = t ?? { budgets: [], movements: [] }),
        error: (e: unknown) => (this.errorMessage = this.errors.messageFor(e, 'adminWallet.treasury.loadError')),
      });
  }

  get canSubmit(): boolean {
    return this.canAllocate && !this.saving && this.appCode !== '' && TREASURY_AMOUNT_PATTERN.test(this.amount.trim()) && Number(this.amount) > 0;
  }

  submit(): void {
    if (!this.canSubmit) return;
    const body = { appCode: this.appCode, amount: requestAmount(this.amount) as RouAmount, direction: this.direction, note: this.note.trim() };
    this.confirmDialog
      .confirm({
        titleKey: 'adminWallet.treasury.confirmTitle.' + this.direction,
        messageKey: 'adminWallet.treasury.confirmMessage.' + this.direction,
        params: { amount: formatMoney(body.amount, false), app: body.appCode },
        icon: 'bi-safe',
      })
      .pipe(
        filter((ok) => ok),
        switchMap(() => {
          this.saving = true;
          return this.service.allocateTreasury(body, this.key.keyFor(body));
        }),
        finalize(() => (this.saving = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (t) => {
          this.key.reset();
          this.treasury = t;
          this.amount = '';
          this.note = '';
          this.notifier.success(this.translate.instant('adminWallet.treasury.saved'));
        },
        error: (e: unknown) => this.errors.notify(e, 'adminWallet.treasury.saveError'),
      });
  }

  trackByApp(_: number, b: { appCode: string }): string {
    return b.appCode;
  }
}
