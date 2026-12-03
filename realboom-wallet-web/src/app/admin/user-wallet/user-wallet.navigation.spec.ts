import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_MODE_ROUTE_DATA, WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { AccountView, AdminUserWallet } from '../shared/wallet.models';
import { WalletUserWallet } from './user-wallet';

function acct(id: string, accountType: string, status = 'ACTIVE'): AccountView {
  return { accountId: id, accountNo: `NO-${id}`, accountType, status, ownerId: 'u1', balance: { code: 'INR', value: 1 } } as unknown as AccountView;
}
function walletOf(accounts: AccountView[]): AdminUserWallet {
  return { userId: 'u1', accounts, perAppByAccount: [{ accountId: 'c1', perApp: [{ appCode: 'M' }] }], agentLink: null } as unknown as AdminUserWallet;
}

describe('WalletUserWallet navigation and actions', () => {
  const route = {} as Record<string, unknown>;
  let router: { navigate: ReturnType<typeof vi.fn> };
  let params$: Subject<ReturnType<typeof convertToParamMap>>;
  let data: Record<string, unknown>;

  beforeEach(() => {
    router = { navigate: vi.fn(() => Promise.resolve(true)) };
    params$ = new Subject();
    data = {};
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(granted: Set<string> | 'all' = 'all', methods: Record<string, unknown> = {}) {
    const h = setupWallet(
      { userWallet: walletOf([acct('c1', 'CUSTOMER_WALLET'), acct('c2', 'CUSTOMER_WALLET', 'FROZEN')]), apps: [{ appCode: 'M' }], setAccountStatus: {}, ...methods },
      granted,
      [
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: { paramMap: params$, snapshot: { data } } },
      ],
    );
    const c = build(WalletUserWallet);
    c.ngOnInit();
    return { c, h };
  }

  it('does not load until a user id is in the route, and trims it when it arrives', () => {
    const { c, h } = create();
    expect(h.service['userWallet']).not.toHaveBeenCalled();
    params$.next(convertToParamMap({ userId: ' u1 ' }));
    expect(c.userId).toBe('u1');
    expect(c.query).toBe('u1');
    expect(h.service['userWallet']).toHaveBeenCalledWith('u1');
    params$.next(convertToParamMap({}));
    expect(c.wallet).toBeNull();
    c.load();
    c.ngOnDestroy();
  });

  it('searches by navigating: sibling when a user is open, child otherwise, nothing when blank', () => {
    const { c } = create();
    c.query = '  ';
    c.search();
    expect(router.navigate).not.toHaveBeenCalled();
    c.query = 'u9';
    c.search();
    expect(router.navigate).toHaveBeenLastCalledWith(['u9'], { relativeTo: expect.anything() });
    params$.next(convertToParamMap({ userId: 'u1' }));
    c.query = 'u9';
    c.search();
    expect(router.navigate).toHaveBeenLastCalledWith(['..', 'u9'], { relativeTo: expect.anything() });
    c.ngOnDestroy();
  });

  it('opens the team movement and goes back to the agents list', () => {
    const { c } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    c.openTeamMovement();
    expect(router.navigate).toHaveBeenLastCalledWith(['..', '..', 'team-movement'], { relativeTo: expect.anything(), queryParams: { user: 'u1' } });
    c.backToAgents();
    expect(router.navigate).toHaveBeenLastCalledWith(['..'], { relativeTo: expect.anything() });
    c.ngOnDestroy();
  });

  it('shows a load error and clears the wallet', () => {
    const { c } = create('all', { userWallet: throwError(() => new Error('x')) });
    params$.next(convertToParamMap({ userId: 'u1' }));
    expect(c.wallet).toBeNull();
    expect(c.errorMessage).toBe('failed');
    c.ngOnDestroy();
  });

  it('tolerates an app list failure and skips it without the privilege', () => {
    const { c } = create('all', { apps: throwError(() => new Error('x')) });
    expect(c.apps).toEqual([]);
    c.ngOnDestroy();
    const { c: noList, h } = create(new Set([WALLET_PRIVILEGES.userWalletRead]));
    expect(h.service['apps']).not.toHaveBeenCalled();
    noList.ngOnDestroy();
  });

  it('keeps the selected account across a reload and exposes its per-app totals', () => {
    const { c } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    c.selectAccount(c.wallet!.accounts[1]);
    expect(c.selectedAccount?.accountId).toBe('c2');
    c.load();
    expect(c.selectedAccountId).toBe('c2');
    expect(c.perAppFor('c1')).toEqual([{ appCode: 'M' }]);
    expect(c.perAppFor('nope')).toEqual([]);
    expect(c.trackByAccount(0, c.wallet!.accounts[0])).toBe('c1');
    c.ngOnDestroy();
  });

  it('has no selected account and no per-app totals before a wallet is loaded', () => {
    const { c } = create();
    expect(c.selectedAccount).toBeNull();
    expect(c.perAppFor('c1')).toEqual([]);
    expect(c.adjustableAccounts).toEqual([]);
    expect(c.floatAccount).toBeNull();
    expect(c.canGrant()).toBe(false);
    expect(c.canTopup()).toBe(false);
    expect(c.canSetCreditLimit()).toBe(false);
    c.ngOnDestroy();
  });

  it('treats the agents route as an agent view and hides grant there', () => {
    data[WALLET_MODE_ROUTE_DATA] = 'agent';
    const { c } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    expect(c.mode).toBe('agent');
    expect(c.isAgent).toBe(true);
    expect(c.canGrant()).toBe(false);
    expect(c.canTopup()).toBe(true);
    expect(c.canSetCreditLimit()).toBe(true);
    c.ngOnDestroy();
  });

  it('recognises an agent by its float account on the user route', () => {
    const { c } = create('all', { userWallet: walletOf([acct('f', 'AGENT_FLOAT')]) });
    params$.next(convertToParamMap({ userId: 'u1' }));
    expect(c.floatAccount?.accountId).toBe('f');
    expect(c.isAgent).toBe(true);
    c.ngOnDestroy();
  });

  it('opens, closes and completes a money action (reloading after it)', () => {
    const { c, h } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    c.openAction('grant' as never);
    expect(c.activeAction).toBe('grant');
    c.closeAction();
    expect(c.activeAction).toBeNull();
    c.openAction('grant' as never);
    c.onActionDone();
    expect(c.activeAction).toBeNull();
    expect(h.service['userWallet']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('unfreezes a frozen account with a reason', () => {
    const { c, h } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    c.changeStatus(c.wallet!.accounts[1]);
    expect(h.service['setAccountStatus']).toHaveBeenCalledWith('c2', { status: 'ACTIVE', reason: 'because' });
    expect(h.notifier.success).toHaveBeenCalled();
    expect(c.busyAccountId).toBeNull();
    c.ngOnDestroy();
  });

  it('does nothing when the status dialog is cancelled and reports a failure', () => {
    const { c, h } = create();
    params$.next(convertToParamMap({ userId: 'u1' }));
    h.confirm.confirmWithReason.mockReturnValueOnce(of(null));
    c.changeStatus(c.wallet!.accounts[0]);
    expect(h.service['setAccountStatus']).not.toHaveBeenCalled();
    h.service['setAccountStatus'].mockReturnValue(throwError(() => new Error('x')));
    c.changeStatus(c.wallet!.accounts[0]);
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.users.statusError');
    expect(c.busyAccountId).toBeNull();
    c.ngOnDestroy();
  });
});
