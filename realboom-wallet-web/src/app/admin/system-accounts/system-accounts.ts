import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject, merge } from 'rxjs';
import { filter, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { formatMoney } from '../../shared/utils/money.util';
import { CashHandover } from '../../agent/agent-wallet.models';
import { IdempotencyKeyHolder } from '../shared/wallet-idempotency';
import { amountToText, isPositiveAmount, requestAmount, toCents } from '../shared/wallet-amount.util';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import {
  ACCOUNT_STATUS_TONES,
  SYSTEM_ACCOUNT_TYPES,
  WALLET_PRIVILEGES,
  WALLET_SYSTEM_ACCOUNTS_PAGE_SIZE,
} from '../shared/wallet.constants';
import { AccountType, AccountView, WalletApp } from '../shared/wallet.models';

/** System accounts ledger (`/admin/system-accounts`): SYSTEM accounts by app and type; click -> entries. */
@Component({
  selector: 'app-wallet-system-accounts',
  standalone: false,
  templateUrl: './system-accounts.html',
  styleUrl: './system-accounts.scss',
})
export class WalletSystemAccounts implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly settleKey = new IdempotencyKeyHolder();
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly types = SYSTEM_ACCOUNT_TYPES;
  readonly statusTones = ACCOUNT_STATUS_TONES;
  readonly pageSize = WALLET_SYSTEM_ACCOUNTS_PAGE_SIZE;
  /** Entries open only with WALLET_ADMIN_ACCOUNT_ENTRY_LIST. */
  readonly canSeeEntries = this.access.can(WALLET_PRIVILEGES.accountEntryList);

  /** Staff who collected cash and have not yet handed it over, and the handover being filled in. */
  collectors: AccountView[] = [];
  settling: { account: AccountView; amount: string; note: string; appCode: string } | null = null;
  /** Apps a handover can be recorded against: a collector's cash account is not tied to one app, so the admin says which. */
  apps: { appCode: string; displayName: string }[] = [];
  settleBusy = false;
  readonly canSettle = this.access.can(WALLET_PRIVILEGES.cashSettlementCreate);

  /** Handover requests waiting for a decision, and the one being confirmed. */
  requests: CashHandover[] = [];
  confirming: { request: CashHandover; appCode: string; note: string } | null = null;
  readonly canDecide = this.access.can(WALLET_PRIVILEGES.cashHandoverConfirm);

  /** Every wallet app, for the app filter dropdown (empty without WALLET_ADMIN_APP_LIST: the filter is then a free-text box). */
  appOptions: WalletApp[] = [];
  readonly canListApps = this.access.can(WALLET_PRIVILEGES.appList);

  /** The two tabs of the screen: the platform's accounts, and the cash staff collected and have not yet handed over. */
  activeTab: 'accounts' | 'cash' = 'accounts';
  /** Width of the popup that shows an account's ledger. */
  readonly ledgerWidth = 960;

  appCode = '';
  type: AccountType | '' = '';
  page = 1;
  rows: AccountView[] = [];
  /** Column headings for the shared table; the cells are drawn by the `rouCell` templates in the page. */
  columns: RouCommonTableColumn<AccountView>[] = [];
  /** Column headings of the two tables on the cash tab. */
  requestColumns: RouCommonTableColumn<CashHandover>[] = [];
  collectorColumns: RouCommonTableColumn<AccountView>[] = [];

  /** Whether a handover request shows its confirm form underneath (the shared table asks for every row). */
  readonly isConfirming = (request: CashHandover): boolean => this.confirming?.request.id === request.id;
  /** Whether a collector shows the receive-cash form underneath. */
  readonly isSettling = (account: AccountView): boolean => this.settling?.account.accountId === account.accountId;
  total = 0;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  selected: AccountView | null = null;

  ngOnInit(): void {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.buildColumns());
    this.load();
    this.loadCollectors();
    this.loadRequests();
  }

  loadRequests(): void {
    this.service.cashHandovers().pipe(takeUntil(this.destroy$)).subscribe({ next: (r) => (this.requests = r ?? []), error: () => (this.requests = []) });
  }

  startConfirm(request: CashHandover): void {
    if (!this.canDecide) return;
    this.confirming = { request, appCode: this.apps.length === 1 ? this.apps[0].appCode : '', note: '' };
  }

  cancelConfirm(): void {
    this.confirming = null;
  }

  /** Confirms the request in the chosen app: the settlement is posted for its amount. */
  confirmRequest(): void {
    const c = this.confirming;
    if (!c || !c.appCode || this.settleBusy) return;
    this.settleBusy = true;
    this.service
      .confirmHandover(c.request.id, { appCode: c.appCode, note: c.note.trim() || undefined })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.settleBusy = false;
          this.confirming = null;
          this.notifier.success(this.translate.instant('adminWallet.cash.done', { amount: formatMoney(c.request.amount, false), app: c.appCode }));
          this.load();
          this.loadCollectors();
          this.loadRequests();
        },
        error: (e: unknown) => {
          this.settleBusy = false;
          this.errors.notify(e, 'adminWallet.cash.failed');
          this.loadRequests();
        },
      });
  }

  /** Rejects a request; a reason is required and is shown to the person. */
  rejectRequest(request: CashHandover): void {
    if (!this.canDecide) return;
    this.confirmDialog
      .confirmWithReason({
        titleKey: 'adminWallet.cash.rejectTitle',
        messageKey: 'adminWallet.cash.rejectMessage',
        params: { amount: formatMoney(request.amount, false) },
        variant: 'warning',
        confirmKey: 'adminWallet.cash.reject',
        required: true,
        maxLength: 500,
      })
      .pipe(
        filter((reason): reason is string => !!reason),
        switchMap((reason) => this.service.rejectHandover(request.id, reason)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: () => this.loadRequests(),
        error: (e: unknown) => this.errors.notify(e, 'adminWallet.cash.failed'),
      });
  }

  /** The cash staff hold: each person's collected cash that has not been confirmed as received. */
  loadCollectors(): void {
    this.service.apps().pipe(takeUntil(this.destroy$)).subscribe({
      next: (apps) => {
        this.appOptions = this.canListApps ? (apps ?? []) : [];
        this.apps = (apps ?? []).filter((a) => a.enabled).map((a) => ({ appCode: a.appCode, displayName: a.displayName }));
      },
      error: () => {
        this.apps = [];
        this.appOptions = [];
      },
    });
    this.service
      .accounts(1, 100, { type: 'COLLECTOR_CASH' })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (view) => (this.collectors = view.items.filter((a) => isPositiveAmount(a.balance))),
        error: () => (this.collectors = []),
      });
  }

  startSettle(account: AccountView): void {
    if (!this.canSettle) return;
    this.settling = { account, amount: amountToText(account.balance), note: '', appCode: account.appCode ?? (this.apps.length === 1 ? this.apps[0].appCode : '') };
  }

  cancelSettle(): void {
    this.settling = null;
    this.settleKey.reset();
  }

  /** The amount is positive and not more than the person holds. */
  get canConfirmSettle(): boolean {
    const s = this.settling;
    return !!s && !this.settleBusy && !!s.appCode && isPositiveAmount(s.amount) && toCents(s.amount) <= toCents(s.account.balance);
  }

  confirmSettle(): void {
    const s = this.settling;
    if (!s || !this.canConfirmSettle) return;
    const request = { collectorUserId: s.account.ownerId, appCode: s.appCode, amount: requestAmount(s.amount) as RouAmount, note: s.note.trim() || undefined };
    this.confirmDialog
      .confirm({
        titleKey: 'adminWallet.cash.confirmTitle',
        messageKey: 'adminWallet.cash.confirmMessage',
        params: { amount: formatMoney(request.amount, false), app: request.appCode },
        icon: 'bi-cash-coin',
      })
      .pipe(
        filter((ok) => ok),
        switchMap(() => {
          this.settleBusy = true;
          return this.service.settleCash(request, this.settleKey.keyFor(request));
        }),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: () => {
          this.settleBusy = false;
          this.settleKey.reset();
          this.settling = null;
          this.notifier.success(this.translate.instant('adminWallet.cash.done', { amount: formatMoney(request.amount, false), app: request.appCode }));
          this.load();
          this.loadCollectors();
        },
        error: (e: unknown) => {
          this.settleBusy = false;
          this.errors.notify(e, 'adminWallet.cash.failed');
        },
      });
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
      .accounts(this.page, this.pageSize, { ownerType: 'SYSTEM', type: this.type, appCode: this.appCode })
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = sortByAppAndType(view.items);
          this.total = view.total;
          this.lastUpdated = new Date();
          if (this.selected && !this.rows.some((r) => r.accountId === this.selected?.accountId)) this.selected = null;
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.systemAccounts.loadError');
        },
      });
  }

  /** App codes present in the loaded accounts (filter options); null app = platform-wide account. */
  get appCodes(): string[] {
    return [...new Set(this.rows.map((r) => r.appCode).filter((c): c is string => !!c))].sort();
  }

  /** Display name of an account's app, or its code when the app list is not available; null for a platform-wide account. */
  appLabelFor(account: AccountView | null): string | null {
    if (!account?.appCode) return null;
    const app = this.appOptions.find((a) => a.appCode === account.appCode);
    return app ? `${app.displayName} (${app.appCode})` : account.appCode;
  }

  onFilter(): void {
    this.page = 1;
    this.selected = null;
    this.load();
  }

  reset(): void {
    this.appCode = '';
    this.type = '';
    this.onFilter();
  }

  onPage(page: number): void {
    this.page = page;
    this.load();
  }

  selectTab(tab: 'accounts' | 'cash'): void {
    this.activeTab = tab;
  }

  /** Handover requests waiting plus staff holding cash: the number on the cash tab. */
  get cashCount(): number {
    return this.requests.length + this.collectors.length;
  }

  closeLedger(): void {
    this.selected = null;
  }

  select(row: AccountView): void {
    if (this.canSeeEntries) this.selected = row;
  }

  trackById(_: number, row: AccountView): string {
    return row.accountId;
  }

  /** Index of the selected account in the rows shown, for the table's highlight; null when none is selected. */
  get selectedIndex(): number | null {
    const at = this.rows.findIndex((r) => r.accountId === this.selected?.accountId);
    return at < 0 ? null : at;
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.requestColumns = [
      { key: 'collectorUserId', label: t('adminWallet.cash.person') },
      { key: 'amount', label: t('adminWallet.cash.amount') },
      { key: 'note', label: t('adminWallet.cash.note') },
      { key: 'requestedAt', label: t('adminWallet.cash.requestedAt') },
    ];
    this.collectorColumns = [
      { key: 'ownerId', label: t('adminWallet.cash.person') },
      { key: 'appCode', label: t('adminWallet.fields.app') },
      { key: 'balance', label: t('adminWallet.cash.held') },
    ];
    this.columns = [
      { key: 'appCode', label: t('adminWallet.fields.app') },
      { key: 'accountType', label: t('adminWallet.fields.accountType') },
      { key: 'accountNo', label: t('adminWallet.fields.accountNo') },
      { key: 'normalSide', label: t('adminWallet.fields.normalSide') },
      { key: 'balance', label: t('adminWallet.fields.balance') },
      { key: 'status', label: t('walletAdminShared.fields.status') },
      { key: 'updatedAt', label: t('adminWallet.fields.updatedAt') },
    ];
  }
}

/** Groups the table by app (platform-wide accounts first), then by account type. */
export function sortByAppAndType(rows: readonly AccountView[]): AccountView[] {
  return [...rows].sort((a, b) => (a.appCode ?? '').localeCompare(b.appCode ?? '') || a.accountType.localeCompare(b.accountType));
}
