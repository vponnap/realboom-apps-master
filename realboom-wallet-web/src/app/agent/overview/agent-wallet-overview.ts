import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ACCOUNT_STATUS_LABEL_KEYS, ADMIN_AGENTS_HINT, EMPTY_STAT } from '../agent-wallet.constants';
import { AgentPerAppRow, AgentSummary } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { formatAmount, formatDateTime, labelKeyFor, mergePerApp, walletErrorKey } from '../agent-wallet.utils';

/** The agent's wallet at a glance: float, credit limit, what is available to load, earnings and per-app totals. */
@Component({
  selector: 'app-agent-wallet-overview',
  standalone: false,
  templateUrl: './agent-wallet-overview.html',
  styleUrl: './agent-wallet-overview.scss',
})
export class AgentWalletOverview implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly wallet = inject(AgentWalletService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<void>();

  readonly adminHint = ADMIN_AGENTS_HINT;

  summary: AgentSummary | null = null;
  stats: RouStatCardItem[] = [];
  rows: AgentPerAppRow[] = [];
  columns: RouCommonTableColumn<AgentPerAppRow>[] = [];
  isLoading = false;
  errorKey: string | null = null;
  lastUpdated: Date | null = null;

  ngOnInit(): void {
    this.buildColumns();
    this.buildStats();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => {
        this.buildColumns();
        this.buildStats();
      });
    this.load();
  }

  ngOnDestroy(): void {
    this.reload$.next();
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.reload$.next();
    this.isLoading = true;
    this.errorKey = null;
    this.wallet
      .summary()
      .pipe(takeUntil(merge(this.destroy$, this.reload$)))
      .subscribe({
        next: (summary) => {
          this.summary = summary;
          this.rows = mergePerApp(summary.floatPerApp ?? [], summary.earningsPerApp ?? []);
          this.buildStats();
          this.lastUpdated = new Date();
          this.isLoading = false;
        },
        error: (err: unknown) => {
          this.errorKey = walletErrorKey(err);
          this.isLoading = false;
        },
      });
  }

  get statusLabel(): string {
    const status = this.summary?.status ?? '';
    const key = labelKeyFor(ACCOUNT_STATUS_LABEL_KEYS, status);
    return key ? this.translate.instant(key) : status;
  }

  get isFrozen(): boolean {
    return !!this.summary && this.summary.status !== 'ACTIVE';
  }

  private buildStats(): void {
    const s = this.summary;
    const t = (key: string) => this.translate.instant(key);
    // The cards are always on the page; until the summary arrives (or when it cannot be read) they show a dash.
    const value = (amount: RouAmount | null | undefined): string => (s && amount !== undefined ? formatAmount(amount) : EMPTY_STAT);
    this.stats = [
      { label: t('agentWallet.overview.stats.float'), value: value(s?.floatBalance), icon: 'bi-wallet2', tone: 'blue' },
      { label: t('agentWallet.overview.stats.creditLimit'), value: value(s?.creditLimit), icon: 'bi-shield-check', tone: 'purple' },
      { label: t('agentWallet.overview.stats.available'), value: value(s?.available), icon: 'bi-lightning-charge', tone: 'green' },
      { label: t('agentWallet.overview.stats.earnings'), value: value(s?.earningsBalance), icon: 'bi-graph-up-arrow', tone: 'orange' },
    ];
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'appCode', label: t('agentWallet.common.app') },
      { key: 'floatCredit', label: t('agentWallet.overview.columns.floatCredit'), render: (r) => formatAmount(r.floatCredit) },
      { key: 'floatDebit', label: t('agentWallet.overview.columns.floatDebit'), render: (r) => formatAmount(r.floatDebit) },
      { key: 'earningsCredit', label: t('agentWallet.overview.columns.earningsCredit'), render: (r) => formatAmount(r.earningsCredit) },
      { key: 'lastEntryAt', label: t('agentWallet.overview.columns.lastEntryAt'), render: (r) => formatDateTime(r.lastEntryAt, this.rouTimezone.effectiveTimezone()) },
    ];
  }
}
