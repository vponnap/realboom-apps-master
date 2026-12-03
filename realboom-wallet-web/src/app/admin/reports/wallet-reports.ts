import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WALLET_REPORT_TABS, WalletReportTab } from '../shared/wallet.constants';
import { AppSummaryRow, DateRange, SettlementCell } from '../shared/wallet.models';
import { SettlementMatrix, buildSettlementMatrix, defaultReportRange } from './wallet-reports.util';

/**
 * Wallet reports (`/admin/reports`): per-app summary (WALLET_ADMIN_REPORT_APP_SUMMARY) and the inter-app settlement
 * matrix, source app (rows) x consuming app (columns) (WALLET_ADMIN_REPORT_SETTLEMENT). Each tab is shown only with
 * its privilege; both share the date range.
 */
@Component({
  selector: 'app-wallet-reports',
  standalone: false,
  templateUrl: './wallet-reports.html',
  styleUrl: './wallet-reports.scss',
})
export class WalletReports implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  /** Tabs the user may open. */
  readonly tabs = WALLET_REPORT_TABS.filter((t) => this.access.can(t.privilege));
  tab: WalletReportTab | null = this.tabs[0]?.id ?? null;

  range: DateRange = defaultReportRange(new Date());
  dateError = false;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  summary: AppSummaryRow[] = [];
  matrix: SettlementMatrix = buildSettlementMatrix([]);

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  select(tab: WalletReportTab): void {
    if (this.tab === tab) return;
    this.tab = tab;
    this.load();
  }

  load(): void {
    this.dateError = !!this.range.from && !!this.range.to && this.range.to < this.range.from;
    if (this.dateError || !this.tab) return;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    const done = (): void => {
      this.loading = false;
      this.lastUpdated = new Date();
    };
    const fail = (e: unknown): void => {
      this.loading = false;
      this.errorMessage = this.errors.messageFor(e, 'adminWallet.reports.loadError');
    };
    if (this.tab === 'appSummary') {
      this.service
        .appSummary(this.range)
        .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
        .subscribe({ next: (rows) => { this.summary = rows ?? []; done(); }, error: fail });
    } else {
      this.service
        .settlement(this.range)
        .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
        .subscribe({ next: (cells: SettlementCell[]) => { this.matrix = buildSettlementMatrix(cells ?? []); done(); }, error: fail });
    }
  }
}
