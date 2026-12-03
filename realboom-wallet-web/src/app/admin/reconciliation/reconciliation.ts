import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { RECON_STATUS_TONES, WALLET_PAGE_SIZE, WALLET_PAGE_SIZE_OPTIONS } from '../shared/wallet.constants';
import { ReconciliationRun } from '../shared/wallet.models';

/** Reconciliation runs (`/admin/reconciliation`): paginated runs; a run with mismatches expands to list them. */
@Component({
  selector: 'app-wallet-reconciliation',
  standalone: false,
  templateUrl: './reconciliation.html',
  styleUrl: './reconciliation.scss',
})
export class WalletReconciliation implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly statusTones = RECON_STATUS_TONES;
  readonly pageSizeOptions = WALLET_PAGE_SIZE_OPTIONS;

  page = 1;
  pageSize = WALLET_PAGE_SIZE;
  rows: ReconciliationRun[] = [];
  /** Column headings for the shared table; the cells are drawn by the `rouCell` templates in the page. */
  columns: RouCommonTableColumn<ReconciliationRun>[] = [];
  total = 0;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  /** Runs whose mismatch list is expanded. */
  readonly expanded = new Set<string>();

  ngOnInit(): void {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
    this.load();
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .reconciliationRuns(this.page, this.pageSize)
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
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.reconciliation.loadError');
        },
      });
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

  canExpand(run: ReconciliationRun): boolean {
    return run.mismatches.length > 0;
  }

  toggle(run: ReconciliationRun): void {
    if (!this.canExpand(run)) return;
    if (this.expanded.has(run.runId)) this.expanded.delete(run.runId);
    else this.expanded.add(run.runId);
  }

  trackById(_: number, run: ReconciliationRun): string {
    return run.runId;
  }

  /** Whether a run shows its mismatch list underneath (the shared table asks for every row). */
  readonly isExpanded = (run: ReconciliationRun): boolean => this.expanded.has(run.runId);

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'expand', label: '' },
      { key: 'startedAt', label: t('adminWallet.fields.startedAt') },
      { key: 'finishedAt', label: t('adminWallet.fields.finishedAt') },
      { key: 'status', label: t('walletAdminShared.fields.status') },
      { key: 'accountsChecked', label: t('adminWallet.fields.accountsChecked') },
      { key: 'mismatchCount', label: t('adminWallet.fields.mismatches') },
      { key: 'runId', label: t('adminWallet.fields.runId') },
    ];
  }
}
