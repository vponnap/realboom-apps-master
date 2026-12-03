import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { Subject } from 'rxjs';
import { finalize, takeUntil } from 'rxjs/operators';
import { AGENT_WALLET_PRIVILEGES, AGENT_WALLET_ROUTES } from '../agent-wallet.constants';
import { TeamMovementView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { walletErrorKey } from '../agent-wallet.utils';

/**
 * The signed-in manager's view of where their credits went down their team: what each person holds, received, shared on
 * and used, with totals per branch. Optionally for one app and a date range. Read-only.
 */
@Component({
  selector: 'app-agent-wallet-team-movement',
  standalone: false,
  templateUrl: './agent-wallet-team-movement.html',
  styleUrl: './agent-wallet-team-movement.scss',
})
export class AgentWalletTeamMovement implements OnInit, OnDestroy {
  private readonly wallet = inject(AgentWalletService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();

  readonly routes = AGENT_WALLET_ROUTES;
  readonly privileges = AGENT_WALLET_PRIVILEGES;

  readonly filters = this.fb.nonNullable.group({ app: [''], from: [''], to: [''] });

  apps: string[] = [];
  view: TeamMovementView | null = null;
  loading = false;
  errorKey: string | null = null;

  ngOnInit(): void {
    // App filter: only apps registered in the wallet (onboarded) and granted to this agent; never the raw token claim.
    this.wallet
      .onboardedAppCodes()
      .pipe(takeUntil(this.destroy$))
      .subscribe((apps) => (this.apps = apps));
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorKey = null;
    this.wallet
      .teamMovement(this.filters.getRawValue())
      .pipe(
        finalize(() => (this.loading = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (view) => (this.view = view),
        error: (err: unknown) => {
          this.view = null;
          this.errorKey = walletErrorKey(err);
        },
      });
  }
}
