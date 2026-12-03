import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import {
  JOURNAL_STATUSES,
  JOURNAL_STATUS_TONES,
  JOURNAL_TYPES,
  WALLET_PAGE_SIZE,
  WALLET_PAGE_SIZE_OPTIONS,
  WALLET_PRIVILEGES,
  WALLET_USER_ID_MAX,
} from '../shared/wallet.constants';
import { JournalFilter, JournalView, WalletApp } from '../shared/wallet.models';
import { emptyJournalFilter } from './wallet-journals.constants';
import { journalSentence } from '../shared/journal-sentence';

/** Journal explorer (`/admin/journals`): filters, paginated list, row -> detail (`journals/:journalId`). */
@Component({
  selector: 'app-wallet-journals',
  standalone: false,
  templateUrl: './wallet-journals.html',
  styleUrl: './wallet-journals.scss',
})
export class WalletJournals implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly types = JOURNAL_TYPES;
  readonly statuses = JOURNAL_STATUSES;
  readonly statusTones = JOURNAL_STATUS_TONES;
  readonly pageSizeOptions = WALLET_PAGE_SIZE_OPTIONS;
  readonly userIdMax = WALLET_USER_ID_MAX;
  /** Rows open the detail only for users holding WALLET_ADMIN_JOURNAL_READ. */
  readonly canOpenDetail = this.access.can(WALLET_PRIVILEGES.journalRead);

  filter: JournalFilter = emptyJournalFilter();
  apps: WalletApp[] = [];
  page = 1;
  pageSize = WALLET_PAGE_SIZE;
  rows: JournalView[] = [];
  /** Column headings for the shared table; the cells are drawn by the `rouCell` templates in the page. */
  columns: RouCommonTableColumn<JournalView>[] = [];
  total = 0;
  loading = false;
  errorMessage = '';
  dateError = false;
  lastUpdated: Date | null = null;

  ngOnInit(): void {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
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
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.dateError = !!this.filter.from && !!this.filter.to && this.filter.to < this.filter.from;
    if (this.dateError) return;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .journals(this.page, this.pageSize, this.filter)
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
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.journals.loadError');
        },
      });
  }

  apply(): void {
    this.page = 1;
    this.load();
  }

  reset(): void {
    this.filter = emptyJournalFilter();
    this.apply();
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

  open(row: JournalView): void {
    if (!this.canOpenDetail) return;
    void this.router.navigate([row.journalId], { relativeTo: this.route });
  }

  trackById(_: number, row: JournalView): string {
    return row.journalId;
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'postedAt', label: t('adminWallet.fields.postedAt') },
      { key: 'journalType', label: t('adminWallet.fields.journalType') },
      { key: 'whatHappened', label: t('adminWallet.journals.whatHappened') },
      { key: 'appCode', label: t('adminWallet.fields.app') },
      { key: 'totalAmount', label: t('adminWallet.fields.amount') },
      { key: 'subjectUserId', label: t('adminWallet.fields.subject') },
      { key: 'initiatedByUserId', label: t('adminWallet.fields.initiatedBy') },
      { key: 'status', label: t('walletAdminShared.fields.status') },
    ];
  }

  /** What a posting did, in one plain sentence (key and parameters for the translate pipe). */
  sentence(j: JournalView): { key: string; params: Record<string, string> } {
    return journalSentence(j);
  }
}
