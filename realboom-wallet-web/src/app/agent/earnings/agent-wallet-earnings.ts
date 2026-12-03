import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import {
  AGENT_WALLET_DEFAULT_PAGE_SIZE,
  AGENT_WALLET_PAGE_SIZE_OPTIONS,
  AGENT_WALLET_ROUTES,
  EMPTY_VALUE,
  JOURNAL_TYPE_LABEL_KEYS,
} from '../agent-wallet.constants';
import { AgentEarningsFilters, EntryView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import {
  formatAmount,
  formatDateTime,
  labelKeyFor,
  referenceText,
  sumAmounts,
  walletErrorKey,
} from '../agent-wallet.utils';

/** Commission the agent earned, per app and date range, with the exact total of the page shown. */
@Component({
  selector: 'app-agent-wallet-earnings',
  standalone: false,
  templateUrl: './agent-wallet-earnings.html',
  styleUrl: './agent-wallet-earnings.scss',
})
export class AgentWalletEarnings implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly wallet = inject(AgentWalletService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<void>();

  readonly routes = AGENT_WALLET_ROUTES;
  readonly pageSizeOptions = AGENT_WALLET_PAGE_SIZE_OPTIONS;

  apps: string[] = [];
  filters: AgentEarningsFilters = { app: '', from: '', to: '' };
  rows: EntryView[] = [];
  columns: RouCommonTableColumn<EntryView>[] = [];
  /** Exact sum of the amounts on the current page (decimal string). */
  pageTotal = '0.00';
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

  applyFilters(): void {
    this.page = 0;
    this.load();
  }

  clearFilters(): void {
    this.filters = { app: '', from: '', to: '' };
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
      .earnings(this.filters, this.page, this.pageSize)
      .pipe(takeUntil(merge(this.destroy$, this.reload$)))
      .subscribe({
        next: (res) => {
          this.rows = res.content ?? [];
          this.pageTotal = sumAmounts(this.rows.map((r) => r.amount));
          this.totalElements = res.totalElements ?? this.rows.length;
          this.totalPages = res.totalPages ?? 0;
          this.isLoading = false;
        },
        error: (err: unknown) => {
          this.rows = [];
          this.pageTotal = sumAmounts([]);
          this.errorKey = walletErrorKey(err);
          this.isLoading = false;
        },
      });
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    const type = (code: string) => {
      const key = labelKeyFor(JOURNAL_TYPE_LABEL_KEYS, code);
      return key ? t(key) : code || EMPTY_VALUE;
    };
    this.columns = [
      { key: 'postedAt', label: t('agentWallet.common.columns.date'), render: (r) => formatDateTime(r.postedAt, this.rouTimezone.effectiveTimezone()) },
      { key: 'journalType', label: t('agentWallet.common.columns.type'), render: (r) => type(r.journalType) },
      { key: 'appCode', label: t('agentWallet.common.app') },
      { key: 'amount', label: t('agentWallet.common.columns.amount'), render: (r) => formatAmount(r.amount) },
      { key: 'counterpartyUserId', label: t('agentWallet.earnings.columns.customer') },
      { key: 'reference', label: t('agentWallet.common.columns.reference'), render: referenceText },
    ];
  }
}
