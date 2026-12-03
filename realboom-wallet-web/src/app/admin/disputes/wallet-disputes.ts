import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { filter, finalize, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { formatMoney } from '../../shared/utils/money.util';
import { IdempotencyKeyHolder } from '../shared/wallet-idempotency';
import { amountToText, requestAmount } from '../shared/wallet-amount.util';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletApp, WalletDispute } from '../shared/wallet.models';
import { DISPUTE_AMOUNT_PATTERN, DISPUTE_OUTCOMES, DISPUTE_STATUS_FILTERS, DISPUTE_TEXT_MAX } from './wallet-disputes.constants';

/**
 * Disputes about postings and balances. One administrator raises a dispute; a different one resolves it by rejecting it
 * (no money moves), reversing the disputed posting, or writing off cash a staff member held. The service enforces the
 * second-person rule and the closed-period rule; this screen only asks for what each outcome needs.
 */
@Component({
  selector: 'app-wallet-disputes',
  standalone: false,
  templateUrl: './wallet-disputes.html',
  styleUrl: './wallet-disputes.scss',
})
export class WalletDisputes implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly raiseKey = new IdempotencyKeyHolder();

  readonly outcomes = DISPUTE_OUTCOMES;
  readonly statusFilters = DISPUTE_STATUS_FILTERS;
  readonly textMax = DISPUTE_TEXT_MAX;
  readonly canRaise = this.access.can(WALLET_PRIVILEGES.disputeCreate);
  readonly canResolve = this.access.can(WALLET_PRIVILEGES.disputeResolutionCreate);

  disputes: WalletDispute[] = [];
  apps: WalletApp[] = [];
  status = 'OPEN';
  loading = false;
  raising = false;
  resolving = false;
  errorMessage = '';

  journalId = '';
  subjectUserId = '';
  amount = '';
  reason = '';

  resolveTarget: WalletDispute | null = null;
  outcome = 'REJECTED';
  note = '';
  writeOffApp = '';
  writeOffAmount = '';

  ngOnInit(): void {
    this.load();
    if (this.canResolve) {
      this.service.apps().pipe(takeUntil(this.destroy$)).subscribe({ next: (apps) => (this.apps = (apps ?? []).filter((a) => a.enabled)), error: () => undefined });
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
      .disputes(this.status)
      .pipe(finalize(() => (this.loading = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (list) => (this.disputes = list ?? []),
        error: (e: unknown) => (this.errorMessage = this.errors.messageFor(e, 'adminWallet.disputes.loadError')),
      });
  }

  // ---- raise ----------------------------------------------------------------------------------------------------

  get canRaiseNow(): boolean {
    const amountOk = this.amount.trim() === '' || DISPUTE_AMOUNT_PATTERN.test(this.amount.trim());
    const target = this.journalId.trim() !== '' || this.subjectUserId.trim() !== '';
    return this.canRaise && !this.raising && target && this.reason.trim() !== '' && amountOk;
  }

  raise(): void {
    if (!this.canRaiseNow) return;
    const body = {
      journalId: this.journalId.trim(),
      subjectUserId: this.subjectUserId.trim(),
      amount: requestAmount(this.amount),
      reason: this.reason.trim(),
    };
    this.raising = true;
    this.service
      .raiseDispute(body, this.raiseKey.keyFor(body))
      .pipe(finalize(() => (this.raising = false)), takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.raiseKey.reset();
          this.journalId = this.subjectUserId = this.amount = this.reason = '';
          this.notifier.success(this.translate.instant('adminWallet.disputes.raised'));
          this.load();
        },
        error: (e: unknown) => this.errors.notify(e, 'adminWallet.disputes.raiseError'),
      });
  }

  // ---- resolve --------------------------------------------------------------------------------------------------

  startResolve(dispute: WalletDispute): void {
    this.resolveTarget = dispute;
    this.outcome = 'REJECTED';
    this.note = '';
    this.writeOffApp = this.apps.length === 1 ? this.apps[0].appCode : '';
    this.writeOffAmount = amountToText(dispute.amount);
  }

  cancelResolve(): void {
    this.resolveTarget = null;
  }

  /** What this outcome needs before it can be sent. */
  get canResolveNow(): boolean {
    const d = this.resolveTarget;
    if (!d || this.resolving || this.note.trim() === '') return false;
    if (this.outcome === 'REVERSED') return !!d.journalId;
    if (this.outcome === 'WRITTEN_OFF') return !!d.subjectUserId && this.writeOffApp !== '' && DISPUTE_AMOUNT_PATTERN.test(this.writeOffAmount.trim()) && Number(this.writeOffAmount) > 0;
    return true;
  }

  get needsMoney(): boolean {
    return this.outcome !== 'REJECTED';
  }

  resolve(): void {
    const d = this.resolveTarget;
    if (!d || !this.canResolveNow) return;
    const body = {
      outcome: this.outcome,
      note: this.note.trim(),
      appCode: this.outcome === 'WRITTEN_OFF' ? this.writeOffApp : '',
      amount: this.outcome === 'WRITTEN_OFF' ? requestAmount(this.writeOffAmount) : null,
    };
    const send = () => {
      this.resolving = true;
      return this.service.resolveDispute(d.id, body).pipe(finalize(() => (this.resolving = false)));
    };
    const run$ = this.needsMoney
      ? this.confirmDialog
          .confirm({
            titleKey: 'adminWallet.disputes.confirmTitle.' + this.outcome,
            messageKey: 'adminWallet.disputes.confirmMessage.' + this.outcome,
            params: { amount: formatMoney(body.amount, false), app: body.appCode },
            icon: 'bi-shield-check',
          })
          .pipe(filter((ok) => ok), switchMap(send))
      : send();
    run$.pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.resolveTarget = null;
        this.notifier.success(this.translate.instant('adminWallet.disputes.resolved'));
        this.load();
      },
      error: (e: unknown) => this.errors.notify(e, 'adminWallet.disputes.resolveError'),
    });
  }

  trackById(_: number, d: WalletDispute): string {
    return d.id;
  }
}
