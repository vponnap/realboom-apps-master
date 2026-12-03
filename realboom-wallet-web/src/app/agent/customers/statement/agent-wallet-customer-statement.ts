import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { AGENT_WALLET_ROUTES, CUSTOMER_STATEMENT_PAGE_SIZE } from '../../agent-wallet.constants';
import { CustomerStatement, CustomerStatementLine } from '../../agent-wallet.models';
import { AgentWalletService } from '../../agent-wallet.service';
import { formatAmount, formatDateTime, walletErrorKey } from '../../agent-wallet.utils';

/**
 * A linked customer's wallet, one calendar month at a time: opening balance, every credit and debit with the running
 * balance, and the closing balance. The agent only sees customers linked to them (the service answers NOT_FOUND otherwise).
 */
@Component({
  selector: 'app-agent-wallet-customer-statement',
  standalone: false,
  templateUrl: './agent-wallet-customer-statement.html',
  styleUrl: './agent-wallet-customer-statement.scss',
})
export class AgentWalletCustomerStatement implements OnInit, OnDestroy {
  private readonly wallet = inject(AgentWalletService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<void>();

  readonly pageSize = CUSTOMER_STATEMENT_PAGE_SIZE;
  readonly pageSizeOptions = [CUSTOMER_STATEMENT_PAGE_SIZE];
  readonly format = formatAmount;

  customerUserId = '';
  months: { month: string; count: number }[] = [];
  month: string | null = null;
  statement: CustomerStatement | null = null;
  columns: RouCommonTableColumn<CustomerStatementLine>[] = [];
  page = 0;
  isLoading = false;
  errorKey: string | null = null;

  ngOnInit(): void {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
    this.customerUserId = this.route.snapshot.paramMap.get('customerUserId') ?? '';
    this.loadMonths();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  back(): void {
    void this.router.navigate([AGENT_WALLET_ROUTES.customers]);
  }

  onMonthChange(month: string): void {
    this.month = month;
    this.page = 0;
    this.load();
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  /** The months with activity; the newest one is shown first (the current month when there is no activity at all). */
  private loadMonths(): void {
    this.wallet
      .customerStatementMonths(this.customerUserId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.months = res.months ?? [];
          this.month = this.months[0]?.month ?? null;
          this.load();
        },
        error: (err: unknown) => (this.errorKey = walletErrorKey(err)),
      });
  }

  load(): void {
    this.reload$.next();
    this.isLoading = true;
    this.errorKey = null;
    this.wallet
      .customerStatement(this.customerUserId, this.month, this.page, this.pageSize)
      .pipe(takeUntil(merge(this.destroy$, this.reload$)))
      .subscribe({
        next: (res) => {
          this.statement = res;
          this.month = res.period?.month ?? this.month;
          this.isLoading = false;
        },
        error: (err: unknown) => {
          this.statement = null;
          this.errorKey = walletErrorKey(err);
          this.isLoading = false;
        },
      });
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    const zone = () => this.rouTimezone.effectiveTimezone();
    this.columns = [
      { key: 'postedAt', label: t('agentWallet.customerStatement.columns.date'), render: (r) => formatDateTime(r.postedAt, zone()) },
      { key: 'description', label: t('agentWallet.customerStatement.columns.description') },
      { key: 'appCode', label: t('agentWallet.common.app'), render: (r) => r.appCode ?? '' },
      { key: 'credit', label: t('agentWallet.customerStatement.columns.credit'), render: (r) => (r.credit ? formatAmount(r.credit) : '') },
      { key: 'debit', label: t('agentWallet.customerStatement.columns.debit'), render: (r) => (r.debit ? formatAmount(r.debit) : '') },
      { key: 'balanceAfter', label: t('agentWallet.customerStatement.columns.balance'), render: (r) => formatAmount(r.balanceAfter) },
    ];
  }
}
