import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouAppDialogService, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { finalize, takeUntil } from 'rxjs/operators';
import { AGENT_WALLET_PRIVILEGES, AGENT_WALLET_ROUTES, TEAM_NOTE_MAX_LENGTH } from '../agent-wallet.constants';
import { JournalView, TeamDistributionRequest, TeamMember } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { compareAmounts, formatAmount, normalizeAmountInput, splitEqually, sumAmounts, walletErrorKey } from '../agent-wallet.utils';
import { requestAmount } from '../../admin/shared/wallet-amount.util';

/** One person on the team and what is typed for them. */
export interface TeamRow {
  member: TeamMember;
  included: boolean;
  amount: string;
}

/**
 * A manager sharing the credits in their own wallet with the people who report to them: the same amount for everyone
 * ("split equally") or a different amount each, in one all-or-nothing journal. The team comes from the organization
 * structure on the server, so only direct reports are listed (and accepted). Every submission carries an
 * Idempotency-Key that is reused when the same request is retried, so a retry can never pay the team twice.
 */
@Component({
  selector: 'app-agent-wallet-team',
  standalone: false,
  templateUrl: './agent-wallet-team.html',
  styleUrl: './agent-wallet-team.scss',
})
export class AgentWalletTeam implements OnInit, OnDestroy {
  private readonly wallet = inject(AgentWalletService);
  private readonly dialogs = inject(RouAppDialogService);
  private readonly notify = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();

  readonly privileges = AGENT_WALLET_PRIVILEGES;
  readonly routes = AGENT_WALLET_ROUTES;
  readonly noteMaxLength = TEAM_NOTE_MAX_LENGTH;

  readonly form = this.fb.nonNullable.group({
    appCode: ['', Validators.required],
    total: [''],
    note: ['', Validators.maxLength(TEAM_NOTE_MAX_LENGTH)],
  });

  apps: string[] = [];
  rows: TeamRow[] = [];
  state: 'loading' | 'ready' | 'error' = 'loading';
  errorKey: string | null = null;
  submitting = false;
  /** The manager's own wallet balance, when they may read it; used only for an early warning. */
  balance: RouAmount | null = null;
  lastJournal: JournalView | null = null;

  private attemptKey: string | null = null;
  private attemptFingerprint: string | null = null;

  ngOnInit(): void {
    // Only apps registered in the wallet (onboarded) and granted to this agent; never the raw token claim.
    this.wallet
      .onboardedAppCodes()
      .pipe(takeUntil(this.destroy$))
      .subscribe((apps) => {
        this.apps = apps;
        if (apps.length === 1) this.form.controls.appCode.setValue(apps[0]);
      });
    this.loadTeam();
    this.refreshBalance();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadTeam(): void {
    this.state = 'loading';
    this.wallet
      .team()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (team) => {
          this.rows = team.map((member) => ({ member, included: false, amount: '' }));
          this.state = 'ready';
        },
        error: (err: unknown) => {
          this.errorKey = walletErrorKey(err);
          this.state = 'error';
        },
      });
  }

  label(member: TeamMember): string {
    return member.displayName || member.userId;
  }

  toggle(row: TeamRow): void {
    row.included = !row.included;
  }

  setAmount(row: TeamRow, value: string): void {
    row.amount = value;
    if (value.trim()) row.included = true;
  }

  get includedRows(): TeamRow[] {
    return this.rows.filter((row) => row.included);
  }

  /** The total typed for "split equally" (valid only when it is a positive amount). */
  get totalToSplit(): string | null {
    return normalizeAmountInput(this.form.controls.total.value);
  }

  get canSplit(): boolean {
    return this.includedRows.length > 0 && this.totalToSplit !== null;
  }

  /** Gives every included person the same share of the total; the few cents left over go to the first people. */
  splitEqually(): void {
    const total = this.totalToSplit;
    const included = this.includedRows;
    if (!total || included.length === 0) return;
    splitEqually(total, included.length).forEach((share, index) => (included[index].amount = share));
  }

  clearAmounts(): void {
    this.rows.forEach((row) => (row.amount = ''));
  }

  /** What every included person with a valid amount adds up to. */
  get totalShared(): string {
    return sumAmounts(this.includedRows.map((row) => normalizeAmountInput(row.amount) ?? '0'));
  }

  rowInvalid(row: TeamRow): boolean {
    return row.included && normalizeAmountInput(row.amount) === null;
  }

  get exceedsBalance(): boolean {
    return this.balance !== null && compareAmounts(this.totalShared, this.balance) === 1;
  }

  get canSubmit(): boolean {
    const included = this.includedRows;
    return included.length > 0 && included.every((row) => !this.rowInvalid(row)) && this.form.valid && !this.submitting;
  }

  /** Asks for confirmation with a summary, then submits. */
  submit(): void {
    this.form.markAllAsTouched();
    const request = this.buildRequest();
    if (!request || this.submitting) return;
    const t = (key: string, params?: Record<string, string | number>) => this.translate.instant(key, params);
    this.dialogs
      .confirm({
        title: t('agentWallet.team.confirm.title'),
        message: t('agentWallet.team.confirm.message', {
          total: formatAmount(this.totalShared),
          count: request.items.length,
          app: request.appCode,
        }),
        icon: 'bi-diagram-3',
        variant: 'primary',
        confirmText: t('agentWallet.team.confirm.confirm'),
        cancelText: t('agentWallet.common.cancel'),
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe((ok) => {
        if (ok) this.send(request);
      });
  }

  /** Posts the distribution, reusing the attempt's idempotency key when this exact request is being retried. */
  send(request: TeamDistributionRequest): void {
    const key = this.keyFor(request);
    const count = request.items.length;
    const total = sumAmounts(request.items.map((item) => item.amount));
    this.submitting = true;
    this.errorKey = null;
    this.wallet
      .distribute(request, key)
      .pipe(
        finalize(() => (this.submitting = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (journal) => {
          this.lastJournal = journal;
          this.notify.success(this.translate.instant('agentWallet.team.success', { total: formatAmount(total), count }));
          this.attemptKey = null;
          this.attemptFingerprint = null;
          this.rows.forEach((row) => {
            row.included = false;
            row.amount = '';
          });
          this.form.patchValue({ total: '', note: '' });
          this.refreshBalance();
        },
        error: (err: unknown) => {
          this.errorKey = walletErrorKey(err);
          this.notify.error(this.translate.instant(this.errorKey));
        },
      });
  }

  private buildRequest(): TeamDistributionRequest | null {
    if (!this.canSubmit) return null;
    const note = this.form.controls.note.value.trim();
    return {
      appCode: this.form.controls.appCode.value,
      ...(note ? { note } : {}),
      items: this.includedRows.map((row) => ({
        recipientUserId: row.member.userId,
        amount: requestAmount(normalizeAmountInput(row.amount)) as RouAmount,
      })),
    };
  }

  private keyFor(request: TeamDistributionRequest): string {
    const fingerprint = JSON.stringify([request.appCode, request.note ?? '', request.items.map((i) => [i.recipientUserId, i.amount])]);
    if (!this.attemptKey || this.attemptFingerprint !== fingerprint) {
      this.attemptKey = this.wallet.newIdempotencyKey();
      this.attemptFingerprint = fingerprint;
    }
    return this.attemptKey;
  }

  private refreshBalance(): void {
    if (!this.access.can(AGENT_WALLET_PRIVILEGES.selfRead)) return;
    this.wallet
      .myWallet()
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (wallet) => (this.balance = wallet.balance), error: () => (this.balance = null) });
  }
}
