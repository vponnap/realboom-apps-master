import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import {
  AGENT_WALLET_DEFAULT_PAGE_SIZE,
  AGENT_WALLET_PAGE_SIZE_OPTIONS,
  AGENT_WALLET_PRIVILEGES,
  AGENT_WALLET_ROUTES,
  LINK_SOURCE_LABEL_KEYS,
  LOAD_PREFILL_PARAMS,
} from '../agent-wallet.constants';
import { AgentCustomer } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { formatAmount, formatDateTime, labelKeyFor, walletErrorKey } from '../agent-wallet.utils';

/** Customers linked to the agent, with what the agent loaded, what they consumed and the commission they generated. */
@Component({
  selector: 'app-agent-wallet-customers',
  standalone: false,
  templateUrl: './agent-wallet-customers.html',
  styleUrl: './agent-wallet-customers.scss',
})
export class AgentWalletCustomers implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly wallet = inject(AgentWalletService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<void>();

  readonly routes = AGENT_WALLET_ROUTES;
  readonly privileges = AGENT_WALLET_PRIVILEGES;
  readonly pageSizeOptions = AGENT_WALLET_PAGE_SIZE_OPTIONS;

  rows: AgentCustomer[] = [];
  columns: RouCommonTableColumn<AgentCustomer>[] = [];
  isLoading = false;
  errorKey: string | null = null;
  page = 0;
  pageSize = AGENT_WALLET_DEFAULT_PAGE_SIZE;
  totalElements = 0;
  totalPages = 0;

  ngOnInit(): void {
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

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSizeChange(size: number): void {
    this.pageSize = size;
    this.page = 0;
    this.load();
  }

  /** Opens the load screen with this customer (and their linked app) already chosen. */
  loadCredits(row: AgentCustomer): void {
    void this.router.navigate([AGENT_WALLET_ROUTES.load], {
      queryParams: { [LOAD_PREFILL_PARAMS.customer]: row.customerUserId, [LOAD_PREFILL_PARAMS.app]: row.appCode },
    });
  }

  /** Opens this customer's month-by-month credit and debit statement. */
  viewStatement(row: AgentCustomer): void {
    void this.router.navigate([AGENT_WALLET_ROUTES.customerStatement(row.customerUserId)]);
  }

  load(): void {
    this.reload$.next();
    this.isLoading = true;
    this.errorKey = null;
    this.wallet
      .customers(this.page, this.pageSize)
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
    const source = (code: string) => {
      const key = labelKeyFor(LINK_SOURCE_LABEL_KEYS, code);
      return key ? t(key) : code;
    };
    this.columns = [
      { key: 'customerUserId', label: t('agentWallet.customers.columns.customer') },
      { key: 'appCode', label: t('agentWallet.common.app') },
      { key: 'source', label: t('agentWallet.customers.columns.source'), render: (r) => source(r.source) },
      { key: 'linkedAt', label: t('agentWallet.customers.columns.linkedAt'), render: (r) => formatDateTime(r.linkedAt, this.rouTimezone.effectiveTimezone()) },
      { key: 'totalLoadedByAgent', label: t('agentWallet.customers.columns.loaded'), render: (r) => formatAmount(r.totalLoadedByAgent) },
      { key: 'totalConsumed', label: t('agentWallet.customers.columns.consumed'), render: (r) => formatAmount(r.totalConsumed) },
      { key: 'commissionGenerated', label: t('agentWallet.customers.columns.commission'), render: (r) => formatAmount(r.commissionGenerated) },
      { key: 'currentBalance', label: t('agentWallet.customers.columns.balance'), render: (r) => formatAmount(r.currentBalance) },
    ];
  }
}
