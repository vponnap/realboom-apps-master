import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { IdempotencyKeyHolder } from '../../admin/shared/wallet-idempotency';
import { amountToText, isPositiveAmount, requestAmount, toCents } from '../../admin/shared/wallet-amount.util';
import { WalletErrorService } from '../../admin/shared/wallet-error.service';
import { AGENT_WALLET_PRIVILEGES } from '../agent-wallet.constants';
import { CashHandover, CashHandoverSummary } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';

/**
 * Hand over cash: what I hold from customers, what is already waiting for an administrator, and a request to hand over
 * some or all of the rest. An administrator confirms receipt; until then the request only counts against what I may ask for.
 */
@Component({
  selector: 'app-agent-wallet-cash',
  standalone: false,
  templateUrl: './agent-wallet-cash.html',
  styleUrl: './agent-wallet-cash.scss',
})
export class AgentWalletCash implements OnInit, OnDestroy {
  private readonly service = inject(AgentWalletService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly key = new IdempotencyKeyHolder();

  readonly canRequest = this.access.can(AGENT_WALLET_PRIVILEGES.cashHandoverCreate);
  readonly canCancel = this.access.can(AGENT_WALLET_PRIVILEGES.cashHandoverCancel);

  summary: CashHandoverSummary | null = null;
  amount = '';
  note = '';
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
      .cashHandovers()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (summary) => {
          this.loading = false;
          this.summary = summary;
          if (!this.amount && isPositiveAmount(summary.available)) this.amount = amountToText(summary.available);
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'agentWallet.cash.loadError');
        },
      });
  }

  /** True when there is collected cash I may still ask to hand over. */
  get hasAvailable(): boolean {
    return isPositiveAmount(this.summary?.available ?? null);
  }

  /** A positive amount that is not more than what I may still ask for. */
  get canSubmit(): boolean {
    const s = this.summary;
    return this.canRequest && !this.sending && !!s && isPositiveAmount(this.amount) && toCents(this.amount) <= toCents(s.available);
  }

  submit(): void {
    if (!this.canSubmit) return;
    const body = { amount: requestAmount(this.amount) as RouAmount, note: this.note.trim() || undefined };
    this.sending = true;
    this.service
      .requestHandover(body, this.key.keyFor(body))
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.sending = false;
          this.key.reset();
          this.amount = '';
          this.note = '';
          this.notifier.success(this.translate.instant('agentWallet.cash.requested'));
          this.load();
        },
        error: (e: unknown) => {
          this.sending = false;
          this.errors.notify(e, 'agentWallet.cash.requestFailed');
        },
      });
  }

  cancel(item: CashHandover): void {
    if (!this.canCancel || item.status !== 'PENDING') return;
    this.service
      .cancelHandover(item.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.notifier.success(this.translate.instant('agentWallet.cash.cancelled'));
          this.load();
        },
        error: (e: unknown) => this.errors.notify(e, 'agentWallet.cash.cancelFailed'),
      });
  }

  trackById(_: number, item: CashHandover): string {
    return item.id;
  }
}
