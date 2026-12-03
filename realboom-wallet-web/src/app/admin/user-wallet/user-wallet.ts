import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { filter, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { TranslateService } from '@ngx-translate/core';
import { WalletValueAction, VALUE_ACTION_TEXTS } from '../shared/value-form/value-form.constants';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import {
  ACCOUNT_STATUS_TONES,
  LINK_STATUS_TONES,
  WALLET_MODE_ROUTE_DATA,
  WALLET_PRIVILEGES,
  WALLET_REASON_MAX,
  WALLET_USER_ID_MAX,
  WalletUserMode,
} from '../shared/wallet.constants';
import { ADJUSTABLE_ACCOUNT_TYPES, USER_ID_PARAM } from './user-wallet.constants';
import { AccountView, AdminUserWallet, AppTotals, WalletApp } from '../shared/wallet.models';

/**
 * One user's wallet (`/admin/users/:userId`, or `/admin/agents/:userId` from the agents list): accounts with
 * status and balances, per-app debit/credit ledger of the selected account, agent link, and the money actions the
 * user's privileges allow (grant, adjust, freeze/unfreeze; float top-up and credit limit for agents).
 */
@Component({
  selector: 'app-wallet-user-wallet',
  standalone: false,
  templateUrl: './user-wallet.html',
  styleUrl: './user-wallet.scss',
})
export class WalletUserWallet implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly mode: WalletUserMode = this.route.snapshot.data[WALLET_MODE_ROUTE_DATA] === 'agent' ? 'agent' : 'user';
  readonly accountTones = ACCOUNT_STATUS_TONES;
  readonly linkTones = LINK_STATUS_TONES;
  readonly userIdMax = WALLET_USER_ID_MAX;
  readonly actionTexts = VALUE_ACTION_TEXTS;
  readonly canSeeEntries = this.access.can(WALLET_PRIVILEGES.accountEntryList);
  readonly teamMovementPrivilege = WALLET_PRIVILEGES.teamMovementRead;
  private readonly canStatus = this.access.can(WALLET_PRIVILEGES.accountStatusUpdate);

  query = '';
  userId = '';
  wallet: AdminUserWallet | null = null;
  apps: WalletApp[] = [];
  selectedAccountId: string | null = null;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  /** Money action whose form is open in the drawer. */
  activeAction: WalletValueAction | null = null;
  busyAccountId: string | null = null;

  ngOnInit(): void {
    this.loadApps();
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const id = (params.get(USER_ID_PARAM) ?? '').trim();
      this.userId = id;
      this.query = id;
      this.wallet = null;
      this.selectedAccountId = null;
      this.activeAction = null;
      if (id) this.load();
    });
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Opens the wallet of the typed user id (navigates, so the URL can be shared and reloaded). */
  search(): void {
    const id = this.query.trim();
    if (!id) return;
    const commands = this.userId ? ['..', id] : [id];
    void this.router.navigate(commands, { relativeTo: this.route });
  }

  /** Opens the team money movement of this user (one level up from users/:userId or agents/:userId, then across). */
  openTeamMovement(): void {
    void this.router.navigate(['..', '..', 'team-movement'], { relativeTo: this.route, queryParams: { user: this.userId } });
  }

  backToAgents(): void {
    void this.router.navigate(['..'], { relativeTo: this.route });
  }

  load(): void {
    if (!this.userId) return;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .userWallet(this.userId)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (wallet) => {
          this.loading = false;
          this.wallet = wallet;
          this.lastUpdated = new Date();
          const stillThere = wallet.accounts.some((a) => a.accountId === this.selectedAccountId);
          this.selectedAccountId = stillThere ? this.selectedAccountId : (wallet.accounts[0]?.accountId ?? null);
        },
        error: (e: unknown) => {
          this.loading = false;
          this.wallet = null;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.users.loadError');
        },
      });
  }

  /** The app list feeds the action forms; without WALLET_ADMIN_APP_LIST the forms take a typed app code. */
  private loadApps(): void {
    if (!this.access.can(WALLET_PRIVILEGES.appList)) return;
    this.service
      .apps()
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (apps) => (this.apps = apps ?? []), error: () => (this.apps = []) });
  }

  get selectedAccount(): AccountView | null {
    return this.wallet?.accounts.find((a) => a.accountId === this.selectedAccountId) ?? null;
  }

  perAppFor(accountId: string): AppTotals[] {
    return this.wallet?.perAppByAccount.find((p) => p.accountId === accountId)?.perApp ?? [];
  }

  selectAccount(account: AccountView): void {
    this.selectedAccountId = account.accountId;
  }

  /** Accounts a manual adjustment may target (customer wallet, agent float and earnings). */
  get adjustableAccounts(): AccountView[] {
    return (this.wallet?.accounts ?? []).filter((a) => ADJUSTABLE_ACCOUNT_TYPES.includes(a.accountType) && a.status !== 'CLOSED');
  }

  get floatAccount(): AccountView | null {
    return this.wallet?.accounts.find((a) => a.accountType === 'AGENT_FLOAT') ?? null;
  }

  /** True on the agents route or when the user owns an agent float account. */
  get isAgent(): boolean {
    return this.mode === 'agent' || this.floatAccount !== null;
  }

  canGrant(): boolean {
    return !!this.wallet && this.mode === 'user' && this.access.can(WALLET_PRIVILEGES.grantCreate);
  }

  canAdjust(): boolean {
    return this.adjustableAccounts.length > 0 && this.access.can(WALLET_PRIVILEGES.adjustmentCreate);
  }

  canTopup(): boolean {
    return !!this.wallet && this.isAgent && this.access.can(WALLET_PRIVILEGES.agentFloatTopup);
  }

  canSetCreditLimit(): boolean {
    return !!this.wallet && this.isAgent && this.access.can(WALLET_PRIVILEGES.agentCreditLimitUpdate);
  }

  canFreeze(account: AccountView): boolean {
    return this.canStatus && account.status === 'ACTIVE';
  }

  canUnfreeze(account: AccountView): boolean {
    return this.canStatus && account.status === 'FROZEN';
  }

  openAction(action: WalletValueAction): void {
    this.activeAction = action;
  }

  closeAction(): void {
    this.activeAction = null;
  }

  onActionDone(): void {
    this.activeAction = null;
    this.load();
  }

  /** Freeze (ACTIVE -> FROZEN) or unfreeze (FROZEN -> ACTIVE) after a confirmation with a mandatory reason. */
  changeStatus(account: AccountView): void {
    const freeze = account.status === 'ACTIVE';
    if (freeze ? !this.canFreeze(account) : !this.canUnfreeze(account)) return;
    this.confirmDialog
      .confirmWithReason({
        titleKey: freeze ? 'adminWallet.users.freezeTitle' : 'adminWallet.users.unfreezeTitle',
        messageKey: freeze ? 'adminWallet.users.freezeMessage' : 'adminWallet.users.unfreezeMessage',
        params: { account: account.accountNo },
        variant: freeze ? 'danger' : 'warning',
        confirmKey: freeze ? 'adminWallet.users.freeze' : 'adminWallet.users.unfreeze',
        required: true,
        maxLength: WALLET_REASON_MAX,
      })
      .pipe(
        filter((reason): reason is string => !!reason),
        switchMap((reason) => {
          this.busyAccountId = account.accountId;
          return this.service.setAccountStatus(account.accountId, { status: freeze ? 'FROZEN' : 'ACTIVE', reason });
        }),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: () => {
          this.busyAccountId = null;
          this.notifier.success(this.translate.instant(freeze ? 'adminWallet.users.frozen' : 'adminWallet.users.unfrozen'));
          this.load();
        },
        error: (e: unknown) => {
          this.busyAccountId = null;
          this.errors.notify(e, 'adminWallet.users.statusError');
        },
      });
  }

  trackByAccount(_: number, a: AccountView): string {
    return a.accountId;
  }
}
