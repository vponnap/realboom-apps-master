import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, distinctUntilChanged, takeUntil } from 'rxjs/operators';
import { WalletValueAction, VALUE_ACTION_TEXTS } from '../shared/value-form/value-form.constants';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import {
  ACCOUNT_STATUSES,
  ACCOUNT_STATUS_TONES,
  WALLET_PAGE_SIZE,
  WALLET_PAGE_SIZE_OPTIONS,
  WALLET_PRIVILEGES,
  WALLET_SEARCH_DEBOUNCE_MS,
  WALLET_USER_ID_MAX,
} from '../shared/wallet.constants';
import { AccountStatus, AccountView, WalletApp } from '../shared/wallet.models';

/** Agents (`/admin/agents`): AGENT_FLOAT accounts with balance, credit limit and status; top-up, credit limit, drill-down. */
@Component({
  selector: 'app-wallet-agents',
  standalone: false,
  templateUrl: './wallet-agents.html',
  styleUrl: './wallet-agents.scss',
})
export class WalletAgents implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();
  private readonly search$ = new Subject<string>();

  readonly statuses = ACCOUNT_STATUSES;
  readonly statusTones = ACCOUNT_STATUS_TONES;
  readonly pageSizeOptions = WALLET_PAGE_SIZE_OPTIONS;
  readonly userIdMax = WALLET_USER_ID_MAX;
  readonly actionTexts = VALUE_ACTION_TEXTS;
  /** The agent's wallet opens only for users who may read user wallets. */
  readonly canOpenWallet = this.access.can(WALLET_PRIVILEGES.userWalletRead);

  ownerId = '';
  status: AccountStatus | '' = '';
  page = 1;
  pageSize = WALLET_PAGE_SIZE;
  rows: AccountView[] = [];
  total = 0;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  apps: WalletApp[] = [];
  /** Agent account whose top-up / credit-limit form is open. */
  actionTarget: AccountView | null = null;
  activeAction: WalletValueAction | null = null;

  ngOnInit(): void {
    this.search$
      .pipe(debounceTime(WALLET_SEARCH_DEBOUNCE_MS), distinctUntilChanged(), takeUntil(this.destroy$))
      .subscribe(() => this.onFilter());
    if (this.access.can(WALLET_PRIVILEGES.appList)) {
      this.service
        .apps()
        .pipe(takeUntil(this.destroy$))
        .subscribe({ next: (apps) => (this.apps = apps ?? []), error: () => (this.apps = []) });
    }
    this.load();
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.search$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .accounts(this.page, this.pageSize, { type: 'AGENT_FLOAT', ownerId: this.ownerId, status: this.status })
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.agents.loadError');
        },
      });
  }

  onSearchInput(value: string): void {
    this.search$.next(value.trim());
  }

  onFilter(): void {
    this.page = 1;
    this.load();
  }

  reset(): void {
    this.ownerId = '';
    this.status = '';
    this.onFilter();
  }

  onPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.load();
  }

  open(row: AccountView): void {
    if (!this.canOpenWallet) return;
    void this.router.navigate([row.ownerId], { relativeTo: this.route });
  }

  openAction(row: AccountView, action: WalletValueAction): void {
    this.actionTarget = row;
    this.activeAction = action;
  }

  closeAction(): void {
    this.actionTarget = null;
    this.activeAction = null;
  }

  onActionDone(): void {
    this.closeAction();
    this.load();
  }

  trackById(_: number, row: AccountView): string {
    return row.accountId;
  }
}
