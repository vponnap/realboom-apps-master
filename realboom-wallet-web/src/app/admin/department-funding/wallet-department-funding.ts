import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, from, of } from 'rxjs';
import { catchError, concatMap, filter, finalize, map, switchMap, takeUntil, toArray } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { IdempotencyKeyHolder } from '../shared/wallet-idempotency';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_PRIVILEGES, WALLET_REASON_MAX } from '../shared/wallet.constants';
import { DepartmentHead, WalletApp } from '../shared/wallet.models';
import { isPositiveAmount, normalizeAmount, requestAmount, sumAmounts } from '../shared/wallet-amount.util';
import { formatMoney } from '../../shared/utils/money.util';
import { FundingRow } from './wallet-department-funding.models';

/**
 * Add credits to the heads of the organization's departments (as set up in the org builder), one confirm for all of
 * them. Each head gets their own grant with their own idempotency key, so a retry after a failure never pays anyone
 * twice. The credits land in the head's personal wallet; from there the head shares with their own team.
 */
@Component({
  selector: 'app-wallet-department-funding',
  standalone: false,
  templateUrl: './wallet-department-funding.html',
  styleUrl: './wallet-department-funding.scss',
})
export class WalletDepartmentFunding implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly keys = new Map<string, IdempotencyKeyHolder>();

  readonly reasonMax = WALLET_REASON_MAX;
  readonly canGrant = this.access.can(WALLET_PRIVILEGES.grantCreate);

  rows: FundingRow[] = [];
  apps: WalletApp[] = [];
  appCode = '';
  reason = '';
  sameAmount = '';
  loading = false;
  sending = false;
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
      .departmentHeads()
      .pipe(
        switchMap((heads) => this.service.apps().pipe(map((apps) => ({ heads, apps })))),
        finalize(() => (this.loading = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: ({ heads, apps }) => {
          this.rows = (heads ?? []).map((head: DepartmentHead): FundingRow => ({ head, selected: false, amount: '', status: 'idle', error: '' }));
          this.apps = (apps ?? []).filter((a) => a.enabled && a.canIssue);
          if (!this.appCode && this.apps.length === 1) this.appCode = this.apps[0].appCode;
        },
        error: (e: unknown) => (this.errorMessage = this.errors.messageFor(e, 'adminWallet.departmentFunding.loadError')),
      });
  }

  get selected(): FundingRow[] {
    return this.rows.filter((r) => r.selected);
  }

  get total(): RouAmount {
    return sumAmounts(this.selected.map((r) => r.amount));
  }

  /** Every selected head has a valid positive amount, and an app and a reason are given. */
  get canSubmit(): boolean {
    return (
      this.canGrant &&
      !this.sending &&
      !!this.appCode &&
      !!this.reason.trim() &&
      this.selected.length > 0 &&
      this.selected.every((r) => this.amountValid(r))
    );
  }

  amountValid(row: FundingRow): boolean {
    return isPositiveAmount(row.amount);
  }

  toggleAll(checked: boolean): void {
    this.rows.forEach((r) => (r.selected = checked && r.status !== 'done'));
  }

  /** Puts the same amount on every selected head (the heads can still be changed one by one afterwards). */
  applySameAmount(): void {
    if (!isPositiveAmount(this.sameAmount)) return;
    const amount = normalizeAmount(this.sameAmount);
    this.selected.forEach((r) => (r.amount = amount));
  }

  submit(): void {
    if (!this.canSubmit) return;
    const targets = this.selected;
    this.confirmDialog
      .confirm({
        titleKey: 'adminWallet.departmentFunding.confirmTitle',
        messageKey: 'adminWallet.departmentFunding.confirmMessage',
        params: { count: targets.length, total: formatMoney(this.total, false), app: this.appCode },
        icon: 'bi-cash-coin',
      })
      .pipe(
        filter((ok) => ok),
        takeUntil(this.destroy$),
      )
      .subscribe(() => this.send(targets));
  }

  private send(targets: FundingRow[]): void {
    this.sending = true;
    const reason = this.reason.trim();
    from(targets)
      .pipe(
        concatMap((row) => {
          row.status = 'sending';
          row.error = '';
          const request = { userId: row.head.userId, amount: requestAmount(row.amount) as RouAmount, appCode: this.appCode, reason };
          const holder = this.keys.get(row.head.userId) ?? new IdempotencyKeyHolder();
          this.keys.set(row.head.userId, holder);
          return this.service.grant(request, holder.keyFor(request)).pipe(
            map(() => {
              row.status = 'done';
              row.selected = false;
              holder.reset();
              return true;
            }),
            catchError((e: unknown) => {
              row.status = 'failed';
              row.error = this.errors.messageFor(e, 'adminWallet.departmentFunding.rowFailed');
              return of(false);
            }),
          );
        }),
        toArray(),
        finalize(() => (this.sending = false)),
        takeUntil(this.destroy$),
      )
      .subscribe((results) => {
        const done = results.filter(Boolean).length;
        const failed = results.length - done;
        this.notifier.success(
          this.translate.instant(failed ? 'adminWallet.departmentFunding.partial' : 'adminWallet.departmentFunding.sent', { done, failed }),
        );
      });
  }

  trackByUnit(_: number, row: FundingRow): string {
    return row.head.unitId;
  }
}
