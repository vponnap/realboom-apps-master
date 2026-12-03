import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import {
  AGENT_WALLET_DEFAULT_PAGE_SIZE,
  AGENT_WALLET_PAGE_SIZE_OPTIONS,
  AGENT_WALLET_ROUTES,
  DIRECTION_LABEL_KEYS,
  EMPTY_VALUE,
  JOURNAL_TYPE_LABEL_KEYS,
  LEDGER_ACCOUNTS,
  LEDGER_ACCOUNT_LABEL_KEYS,
  WALLET_DIRECTIONS,
} from '../agent-wallet.constants';
import { AgentLedgerAccount, AgentTransactionFilters, EntryView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import {
  emptyTransactionFilters,
  formatAmount,
  formatDateTime,
  labelKeyFor,
  referenceText,
  walletErrorKey,
} from '../agent-wallet.utils';

/** The agent's float and earnings ledgers (one tab each), filterable by app, direction and date. */
@Component({
  selector: 'app-agent-wallet-transactions',
  standalone: false,
  templateUrl: './agent-wallet-transactions.html',
  styleUrl: './agent-wallet-transactions.scss',
})
export class AgentWalletTransactions implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly wallet = inject(AgentWalletService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<void>();

  readonly routes = AGENT_WALLET_ROUTES;
  readonly accounts = LEDGER_ACCOUNTS;
  readonly accountLabelKeys = LEDGER_ACCOUNT_LABEL_KEYS;
  readonly directions = WALLET_DIRECTIONS;
  readonly directionLabelKeys = DIRECTION_LABEL_KEYS;
  readonly pageSizeOptions = AGENT_WALLET_PAGE_SIZE_OPTIONS;

  apps: string[] = [];
  filters: AgentTransactionFilters = emptyTransactionFilters('FLOAT');
  rows: EntryView[] = [];
  columns: RouCommonTableColumn<EntryView>[] = [];
  isLoading = false;
  errorKey: string | null = null;
  page = 0;
  pageSize = AGENT_WALLET_DEFAULT_PAGE_SIZE;
  totalElements = 0;
  totalPages = 0;

  ngOnInit(): void {
    // App filter: only apps registered in the wallet (onboarded) and granted to this agent; never the raw token claim.
    this.wallet
      .onboardedAppCodes()
      .pipe(takeUntil(this.destroy$))
      .subscribe((apps) => (this.apps = apps));
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  selectAccount(account: AgentLedgerAccount): void {
    if (account === this.filters.account) return;
    this.filters = { ...this.filters, account };
    this.applyFilters();
  }

  applyFilters(): void {
    this.page = 0;
    this.load();
  }

  clearFilters(): void {
    this.filters = emptyTransactionFilters(this.filters.account);
    this.applyFilters();
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSizeChange(size: number): void {
    this.pageSize = size;
    this.page = 0;
    this.load();
  }

  load(): void {
    this.reload$.next();
    this.isLoading = true;
    this.errorKey = null;
    this.wallet
      .transactions(this.filters, this.page, this.pageSize)
      .pipe(takeUntil(merge(this.destroy$, this.reload$)))
      .subscribe({
        next: (res) => {
          this.rows = res.content ?? [];
          this.totalElements = res.totalElements ?? this.rows.length;
          this.totalPages = res.totalPages ?? 0;
          this.isLoading = false;
        },
        error: (err: unknown) => {
          this.rows = [];
          this.errorKey = walletErrorKey(err);
          this.isLoading = false;
        },
      });
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    const label = (keys: Readonly<Record<string, string>>, code: string) => {
      const key = labelKeyFor(keys, code);
      return key ? t(key) : code || EMPTY_VALUE;
    };
    this.columns = [
      { key: 'postedAt', label: t('agentWallet.common.columns.date'), render: (r) => formatDateTime(r.postedAt, this.rouTimezone.effectiveTimezone()) },
      { key: 'journalType', label: t('agentWallet.common.columns.type'), render: (r) => label(JOURNAL_TYPE_LABEL_KEYS, r.journalType) },
      { key: 'direction', label: t('agentWallet.common.columns.direction'), render: (r) => label(DIRECTION_LABEL_KEYS, r.direction) },
      { key: 'amount', label: t('agentWallet.common.columns.amount'), render: (r) => formatAmount(r.amount) },
      { key: 'appCode', label: t('agentWallet.common.app') },
      { key: 'balanceAfter', label: t('agentWallet.common.columns.balanceAfter'), render: (r) => formatAmount(r.balanceAfter) },
      { key: 'reference', label: t('agentWallet.common.columns.reference'), render: referenceText },
    ];
  }
}
