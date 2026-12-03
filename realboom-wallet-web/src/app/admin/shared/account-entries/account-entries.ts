import { Component, Input, OnChanges, OnDestroy, SimpleChanges, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { PrivilegeService } from '../../../core/services/privilege.service';
import { sumAmounts } from '../wallet-amount.util';
import { WalletAdminService } from '../wallet-admin.service';
import { WalletErrorService } from '../wallet-error.service';
import {
  ADMIN_WALLET_PERMISSIONS,
  DIRECTIONS,
  DIRECTION_TONES,
  JOURNAL_STATUS_TONES,
  WALLET_PAGE_SIZE,
  WALLET_PAGE_SIZE_OPTIONS,
} from '../wallet.constants';
import { AccountView, AppTotals, Direction, EntryView } from '../wallet.models';

/**
 * Per-app debit / credit ledger of one account: app tabs (all apps or one), direction tabs (all, credit, debit),
 * the app's credit/debit totals and the paginated entries (GET /admin/accounts/{id}/entries). The parent shows it
 * only to users holding WALLET_ADMIN_ACCOUNT_ENTRY_LIST.
 */
@Component({
  selector: 'app-wallet-account-entries',
  standalone: false,
  templateUrl: './account-entries.html',
  styleUrl: './account-entries.scss',
})
export class WalletAccountEntries implements OnChanges, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly privileges = inject(PrivilegeService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  @Input({ required: true }) account!: AccountView;
  /** Per-app totals of this account (from the user wallet); app tabs are built from them. */
  @Input() perApp: readonly AppTotals[] = [];
  /** Router link (relative to the host route) of the journals list, used for journal links. */
  @Input() journalsLink = '../journals';
  /** Show which app the account belongs to in the header (system accounts: an account is per app or platform-wide). */
  @Input() showAccountApp = false;
  /** Display text of the account's app; null/empty means the account is platform-wide. */
  @Input() accountApp: string | null = null;

  readonly directions = DIRECTIONS;
  readonly directionTones = DIRECTION_TONES;
  readonly journalStatusTones = JOURNAL_STATUS_TONES;
  readonly pageSizeOptions = WALLET_PAGE_SIZE_OPTIONS;
  /** Journal ids link to the journal detail only for users who may open the journals screen. */
  readonly canOpenJournals = this.privileges.canAccess(ADMIN_WALLET_PERMISSIONS.journals);

  app = '';
  direction: Direction | '' = '';
  page = 1;
  pageSize = WALLET_PAGE_SIZE;
  rows: EntryView[] = [];
  /** Column headings for the shared table; the cells are drawn by the `rouCell` templates in the page. */
  columns: RouCommonTableColumn<EntryView>[] = [];
  total = 0;
  loading = false;
  errorMessage = '';

  constructor() {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
  }

  ngOnChanges(changes: SimpleChanges): void {
    const change = changes['account'];
    if (change && change.previousValue?.accountId !== change.currentValue?.accountId) {
      this.app = '';
      this.direction = '';
      this.page = 1;
      this.load();
    }
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  get appCodes(): string[] {
    return this.perApp.map((p) => p.appCode);
  }

  /** Credit and debit totals of the selected app, or of all apps (exact sums, as `{ code, value }`). */
  get totals(): { credit: RouAmount; debit: RouAmount } {
    const rows = this.app ? this.perApp.filter((p) => p.appCode === this.app) : this.perApp;
    return { credit: sumAmounts(rows.map((r) => r.totalCredit)), debit: sumAmounts(rows.map((r) => r.totalDebit)) };
  }

  selectApp(app: string): void {
    this.app = app;
    this.page = 1;
    this.load();
  }

  selectDirection(direction: Direction | ''): void {
    this.direction = direction;
    this.page = 1;
    this.load();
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

  load(): void {
    if (!this.account) return;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .accountEntries(this.account.accountId, this.page, this.pageSize, { app: this.app, direction: this.direction })
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
        },
        error: (e: unknown) => {
          this.loading = false;
          this.rows = [];
          this.total = 0;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.entries.loadError');
        },
      });
  }

  trackById(_: number, row: EntryView): string {
    return row.entryId;
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'postedAt', label: t('adminWallet.fields.postedAt') },
      { key: 'journalType', label: t('adminWallet.fields.journalType') },
      { key: 'direction', label: t('adminWallet.fields.direction') },
      { key: 'amount', label: t('adminWallet.fields.amount') },
      { key: 'appCode', label: t('adminWallet.fields.app') },
      { key: 'balanceAfter', label: t('adminWallet.fields.balanceAfter') },
      { key: 'reference', label: t('adminWallet.fields.reference') },
      { key: 'status', label: t('walletAdminShared.fields.status') },
    ];
  }
}
