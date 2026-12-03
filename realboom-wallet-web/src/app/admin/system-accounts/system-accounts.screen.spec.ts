import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { build, pageOf, setupWallet } from '../../../testing/wallet-spec';
import { CashHandover } from '../../agent/agent-wallet.models';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { AccountView } from '../shared/wallet.models';
import { WalletSystemAccounts, sortByAppAndType } from './system-accounts';

function account(over: Partial<AccountView>): AccountView {
  return {
    accountId: 'a1', accountNo: 'CC-1', ownerType: 'SYSTEM', ownerId: 'sys', accountType: 'PLATFORM_FLOAT', appCode: null,
    normalSide: 'DEBIT', balance: { code: 'INR', value: 500 }, creditLimit: { code: 'INR', value: 0 }, status: 'ACTIVE', createdAt: '', updatedAt: '', ...over,
  } as AccountView;
}
const REQUEST = { id: 'h1', amount: { code: 'INR', value: 1575 } } as CashHandover;
const APPS = [{ appCode: 'M', displayName: 'Matrimony', enabled: true }, { appCode: 'OFF', displayName: 'Off', enabled: false }];

describe('sortByAppAndType', () => {
  it('puts platform-wide accounts first and then groups by app and type', () => {
    const rows = [
      account({ accountId: '1', appCode: 'B', accountType: 'Z' as never }),
      account({ accountId: '2', appCode: 'A', accountType: 'Y' as never }),
      account({ accountId: '3', appCode: null, accountType: 'Q' as never }),
      account({ accountId: '4', appCode: 'A', accountType: 'X' as never }),
    ];
    expect(sortByAppAndType(rows).map((r) => r.accountId)).toEqual(['3', '4', '2', '1']);
    expect(rows[0].accountId).toBe('1');
  });
});

describe('WalletSystemAccounts screen', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(granted: Set<string> | 'all' = 'all', methods: Record<string, unknown> = {}) {
    const h = setupWallet(
      {
        accounts: pageOf([account({ accountId: 'z', appCode: 'B' }), account({ accountId: 'y', appCode: 'A' })], 2),
        apps: APPS, cashHandovers: [REQUEST], confirmHandover: {}, rejectHandover: {}, settleCash: {}, ...methods,
      },
      granted,
    );
    const c = build(WalletSystemAccounts);
    c.ngOnInit();
    return { c, h };
  }

  it('loads system accounts sorted, the enabled apps and the waiting requests', () => {
    const { c, h } = create();
    expect(h.service['accounts']).toHaveBeenCalledWith(1, 100, { ownerType: 'SYSTEM', type: '', appCode: '' });
    expect(c.rows.map((r) => r.accountId)).toEqual(['y', 'z']);
    expect(c.appCodes).toEqual(['A', 'B']);
    expect(c.apps).toEqual([{ appCode: 'M', displayName: 'Matrimony' }]);
    expect(c.requests).toEqual([REQUEST]);
    expect(c.trackById(0, c.rows[0])).toBe('y');
    c.ngOnDestroy();
  });

  it('shows a load error, and degrades to empty lists when side calls fail', () => {
    const fail = throwError(() => new Error('x'));
    const { c } = create('all', { accounts: fail, apps: fail, cashHandovers: fail });
    expect(c.errorMessage).toBe('failed');
    expect(c.apps).toEqual([]);
    expect(c.collectors).toEqual([]);
    expect(c.requests).toEqual([]);
    c.ngOnDestroy();
  });

  it('filters, resets, pages and drops a selection that is no longer listed', () => {
    const { c, h } = create();
    c.selected = account({ accountId: 'gone' });
    c.appCode = 'A';
    c.type = 'PLATFORM_FLOAT' as never;
    c.onFilter();
    expect(c.selected).toBeNull();
    expect(h.service['accounts']).toHaveBeenLastCalledWith(1, 100, { ownerType: 'SYSTEM', type: 'PLATFORM_FLOAT', appCode: 'A' });
    c.selected = c.rows[0];
    c.load();
    expect(c.selected).toBe(c.rows[0]);
    c.reset();
    expect(c.appCode).toBe('');
    expect(c.type).toBe('');
    c.onPage(2);
    expect(h.service['accounts']).toHaveBeenLastCalledWith(2, 100, expect.anything());
    c.ngOnDestroy();
  });

  it('offers every wallet app in the app filter and names the app of the opened account', () => {
    const { c } = create();
    expect(c.appOptions.map((a) => a.appCode)).toEqual(['M', 'OFF']);
    expect(c.appLabelFor(account({ appCode: 'M' }))).toBe('Matrimony (M)');
    expect(c.appLabelFor(account({ appCode: 'X' }))).toBe('X');
    expect(c.appLabelFor(account({ appCode: null }))).toBeNull();
    expect(c.appLabelFor(null)).toBeNull();
    c.appCode = 'M';
    c.onFilter();
    expect(c.appCode).toBe('M');
    c.ngOnDestroy();
  });

  it('falls back to the free-text app filter without the app-list privilege', () => {
    const { c } = create(new Set([WALLET_PRIVILEGES.accountList]));
    expect(c.canListApps).toBe(false);
    expect(c.appOptions).toEqual([]);
    expect(c.appLabelFor(account({ appCode: 'M' }))).toBe('M');
    c.ngOnDestroy();
  });

  it('opens entries only with the entry-list privilege', () => {
    const { c } = create();
    c.select(c.rows[0]);
    expect(c.selected).toBe(c.rows[0]);
    c.ngOnDestroy();
    const { c: viewer } = create(new Set([WALLET_PRIVILEGES.accountList]));
    viewer.select(viewer.rows[0]);
    expect(viewer.selected).toBeNull();
    viewer.ngOnDestroy();
  });

  describe('handover requests', () => {
    it('does not start a decision without the privilege', () => {
      const { c } = create(new Set());
      c.startConfirm(REQUEST);
      expect(c.confirming).toBeNull();
      c.rejectRequest(REQUEST);
      c.ngOnDestroy();
    });

    it('preselects the only enabled app and can be cancelled', () => {
      const { c } = create();
      c.startConfirm(REQUEST);
      expect(c.confirming).toEqual({ request: REQUEST, appCode: 'M', note: '' });
      c.cancelConfirm();
      expect(c.confirming).toBeNull();
      c.ngOnDestroy();
    });

    it('leaves the app blank when several are enabled', () => {
      const { c } = create('all', { apps: [...APPS, { appCode: 'N', displayName: 'N', enabled: true }] });
      c.startConfirm(REQUEST);
      expect(c.confirming?.appCode).toBe('');
      c.confirmRequest();
      expect(c.confirming).not.toBeNull();
      c.ngOnDestroy();
    });

    it('confirms with the trimmed note, notifies and reloads', () => {
      const { c, h } = create();
      c.startConfirm(REQUEST);
      c.confirming!.note = '  received  ';
      c.confirmRequest();
      expect(h.service['confirmHandover']).toHaveBeenCalledWith('h1', { appCode: 'M', note: 'received' });
      expect(h.notifier.success).toHaveBeenCalled();
      expect(c.confirming).toBeNull();
      expect(h.service['cashHandovers']).toHaveBeenCalledTimes(2);
      c.ngOnDestroy();
    });

    it('sends no note when it is blank', () => {
      const { c, h } = create();
      c.startConfirm(REQUEST);
      c.confirmRequest();
      expect(h.service['confirmHandover']).toHaveBeenCalledWith('h1', { appCode: 'M', note: undefined });
      c.ngOnDestroy();
    });

    it('reports a failed confirmation and refreshes the list', () => {
      const { c, h } = create('all', { confirmHandover: throwError(() => new Error('x')) });
      c.startConfirm(REQUEST);
      c.confirmRequest();
      expect(c.settleBusy).toBe(false);
      expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.cash.failed');
      expect(h.service['cashHandovers']).toHaveBeenCalledTimes(2);
      c.ngOnDestroy();
    });

    it('rejects with the typed reason and reloads', () => {
      const { c, h } = create();
      c.rejectRequest(REQUEST);
      expect(h.confirm.confirmWithReason).toHaveBeenCalledWith(expect.objectContaining({ params: { amount: '1,575.00' }, required: true }));
      expect(h.service['rejectHandover']).toHaveBeenCalledWith('h1', 'because');
      expect(h.service['cashHandovers']).toHaveBeenCalledTimes(2);
      c.ngOnDestroy();
    });

    it('does nothing when the reject dialog is cancelled', () => {
      const { c, h } = create();
      h.confirm.confirmWithReason.mockReturnValue(of(null));
      c.rejectRequest(REQUEST);
      expect(h.service['rejectHandover']).not.toHaveBeenCalled();
      c.ngOnDestroy();
    });

    it('reports a failed rejection', () => {
      const { c, h } = create('all', { rejectHandover: throwError(() => new Error('x')) });
      c.rejectRequest(REQUEST);
      expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.cash.failed');
      c.ngOnDestroy();
    });
  });

  describe('cash settlement by an admin', () => {
    const collector = account({ accountId: 'c', ownerId: 'agent-7', accountType: 'COLLECTOR_CASH', appCode: 'M', balance: { code: 'INR', value: 500 } });

    it('uses the account app when it has one and resets the idempotency key on cancel', () => {
      const { c } = create();
      c.startSettle(collector);
      expect(c.settling?.appCode).toBe('M');
      c.cancelSettle();
      expect(c.settling).toBeNull();
      c.ngOnDestroy();
    });

    it('does not confirm without a settlement or when the dialog is declined', () => {
      const { c, h } = create();
      c.confirmSettle();
      expect(h.confirm.confirm).not.toHaveBeenCalled();
      c.startSettle(collector);
      h.confirm.confirm.mockReturnValue(of(false));
      c.confirmSettle();
      expect(h.service['settleCash']).not.toHaveBeenCalled();
      c.ngOnDestroy();
    });

    it('records the settlement and reloads', () => {
      const { c, h } = create();
      c.startSettle(collector);
      c.settling!.amount = '250';
      c.settling!.note = ' cash ';
      c.confirmSettle();
      expect(h.service['settleCash']).toHaveBeenCalledWith(
        { collectorUserId: 'agent-7', appCode: 'M', amount: { code: 'INR', value: 250 }, note: 'cash' }, expect.any(String),
      );
      expect(c.settling).toBeNull();
      expect(h.notifier.success).toHaveBeenCalled();
      c.ngOnDestroy();
    });

    it('reports a failed settlement and keeps it open for a retry with the same key', () => {
      const { c, h } = create('all', { settleCash: throwError(() => new Error('x')) });
      c.startSettle(collector);
      c.confirmSettle();
      c.confirmSettle();
      expect(h.errors.notify).toHaveBeenCalledTimes(2);
      expect(c.settleBusy).toBe(false);
      expect(c.settling).not.toBeNull();
      expect(h.service['settleCash'].mock.calls[0][1]).toBe(h.service['settleCash'].mock.calls[1][1]);
      c.ngOnDestroy();
    });
  });
});
