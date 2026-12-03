import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { AccountStatus, AccountType, AccountView, AdminUserWallet } from '../shared/wallet.models';
import { WalletUserWallet } from './user-wallet';

function account(id: string, accountType: AccountType, status: AccountStatus = 'ACTIVE'): AccountView {
  return {
    accountId: id, accountNo: `NO-${id}`, ownerType: accountType.startsWith('AGENT') ? 'AGENT' : 'CUSTOMER', ownerId: 'u1', accountType,
    appCode: null, normalSide: 'CREDIT', balance: { code: 'INR', value: 50 }, creditLimit: { code: 'INR', value: 0 }, status, createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  };
}

function wallet(accounts: AccountView[]): AdminUserWallet {
  return { userId: 'u1', accounts, perAppByAccount: [], agentLink: null };
}

describe('WalletUserWallet', () => {
  let privileges: Set<string>;
  let routeData: Record<string, unknown>;
  let service: { userWallet: ReturnType<typeof vi.fn>; apps: ReturnType<typeof vi.fn>; setAccountStatus: ReturnType<typeof vi.fn> };
  let confirm: { confirmWithReason: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    privileges = new Set();
    routeData = {};
    service = {
      userWallet: vi.fn(() => of(wallet([account('c1', 'CUSTOMER_WALLET')]))),
      apps: vi.fn(() => of([])),
      setAccountStatus: vi.fn(() => of(account('c1', 'CUSTOMER_WALLET', 'FROZEN'))),
    };
    confirm = { confirmWithReason: vi.fn(() => of('fraud')) };
    notifier = { success: vi.fn() };
  });

  function create(): WalletUserWallet {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: notifier },
        { provide: ConfirmDialogService, useValue: confirm },
        { provide: RouPrivilegeAccessService, useValue: { can: (code: string) => privileges.has(code) } },
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ userId: 'u1' })), snapshot: { data: routeData } } },
        { provide: Router, useValue: { navigate: vi.fn(() => Promise.resolve(true)) } },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new WalletUserWallet());
    c.ngOnInit();
    return c;
  }

  it('loads the wallet of the user in the route and selects the first account', () => {
    const c = create();

    expect(service.userWallet).toHaveBeenCalledWith('u1');
    expect(c.selectedAccountId).toBe('c1');
    c.ngOnDestroy();
  });

  it('offers no money action and no freeze without the privileges', () => {
    const c = create();

    expect(c.canGrant()).toBe(false);
    expect(c.canAdjust()).toBe(false);
    expect(c.canFreeze(c.wallet!.accounts[0])).toBe(false);
    expect(c.canUnfreeze(account('x', 'CUSTOMER_WALLET', 'FROZEN'))).toBe(false);
    expect(service.apps).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('offers grant with WALLET_ADMIN_GRANT_CREATE, but not on the agent route', () => {
    privileges.add('WALLET_ADMIN_GRANT_CREATE');
    const c = create();
    expect(c.canGrant()).toBe(true);
    c.ngOnDestroy();

    TestBed.resetTestingModule();
    routeData['walletMode'] = 'agent';
    const agentView = create();
    expect(agentView.canGrant()).toBe(false);
    agentView.ngOnDestroy();
  });

  it('offers adjust with WALLET_ADMIN_ADJUSTMENT_CREATE only when an adjustable, open account exists', () => {
    privileges.add('WALLET_ADMIN_ADJUSTMENT_CREATE');
    const c = create();
    expect(c.canAdjust()).toBe(true);
    c.ngOnDestroy();

    TestBed.resetTestingModule();
    service.userWallet.mockReturnValue(of(wallet([account('h1', 'CUSTOMER_HELD'), account('c2', 'CUSTOMER_WALLET', 'CLOSED')])));
    const noTarget = create();
    expect(noTarget.adjustableAccounts).toEqual([]);
    expect(noTarget.canAdjust()).toBe(false);
    noTarget.ngOnDestroy();
  });

  it('offers freeze for an active account and unfreeze for a frozen one with WALLET_ADMIN_ACCOUNT_STATUS_UPDATE', () => {
    privileges.add('WALLET_ADMIN_ACCOUNT_STATUS_UPDATE');
    const c = create();

    expect(c.canFreeze(account('a', 'CUSTOMER_WALLET', 'ACTIVE'))).toBe(true);
    expect(c.canUnfreeze(account('a', 'CUSTOMER_WALLET', 'ACTIVE'))).toBe(false);
    expect(c.canUnfreeze(account('b', 'CUSTOMER_WALLET', 'FROZEN'))).toBe(true);
    expect(c.canFreeze(account('b', 'CUSTOMER_WALLET', 'FROZEN'))).toBe(false);
    expect(c.canFreeze(account('c', 'CUSTOMER_WALLET', 'CLOSED'))).toBe(false);
    expect(c.canUnfreeze(account('c', 'CUSTOMER_WALLET', 'CLOSED'))).toBe(false);
    c.ngOnDestroy();
  });

  it('freezes with the reason and reloads the wallet', () => {
    privileges.add('WALLET_ADMIN_ACCOUNT_STATUS_UPDATE');
    const c = create();
    service.userWallet.mockClear();

    c.changeStatus(c.wallet!.accounts[0]);

    expect(service.setAccountStatus).toHaveBeenCalledWith('c1', { status: 'FROZEN', reason: 'fraud' });
    expect(notifier.success).toHaveBeenCalledTimes(1);
    expect(service.userWallet).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('does not change the status without the privilege', () => {
    const c = create();

    c.changeStatus(c.wallet!.accounts[0]);

    expect(confirm.confirmWithReason).not.toHaveBeenCalled();
    expect(service.setAccountStatus).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('offers float top-up and credit limit only for agents with their privileges', () => {
    privileges.add('WALLET_ADMIN_AGENT_FLOAT_TOPUP');
    privileges.add('WALLET_ADMIN_AGENT_CREDIT_LIMIT_UPDATE');
    const customer = create();
    expect(customer.canTopup()).toBe(false);
    expect(customer.canSetCreditLimit()).toBe(false);
    customer.ngOnDestroy();

    TestBed.resetTestingModule();
    service.userWallet.mockReturnValue(of(wallet([account('f1', 'AGENT_FLOAT')])));
    const agent = create();
    expect(agent.canTopup()).toBe(true);
    expect(agent.canSetCreditLimit()).toBe(true);
    agent.ngOnDestroy();
  });
});
