import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { AccountView } from '../shared/wallet.models';
import { WalletSystemAccounts } from './system-accounts';

function account(over: Partial<AccountView>): AccountView {
  return {
    accountId: 'a1', accountNo: 'CC-1', ownerType: 'AGENT', ownerId: 'agent-7', accountType: 'COLLECTOR_CASH', appCode: null,
    normalSide: 'DEBIT', balance: { code: 'INR', value: 500 }, creditLimit: { code: 'INR', value: 0 }, status: 'ACTIVE', createdAt: '', updatedAt: '', ...over,
  };
}

describe('WalletSystemAccounts cash handover', () => {
  let canSettle: boolean;
  let service: { accounts: ReturnType<typeof vi.fn>; settleCash: ReturnType<typeof vi.fn>; apps: ReturnType<typeof vi.fn>; cashHandovers: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    canSettle = true;
    service = {
      accounts: vi.fn((_page: number, _size: number, filter: { type?: string }) =>
        of({ items: filter.type === 'COLLECTOR_CASH' ? [account({}), account({ accountId: 'a2', ownerId: 'agent-8', balance: { code: 'INR', value: 0 } })] : [], total: 0, page: 1, size: 100 })),
      settleCash: vi.fn(() => of({})),
      cashHandovers: vi.fn(() => of([])),
      apps: vi.fn(() => of([{ appCode: 'MATRIMONY', displayName: 'Matrimony', enabled: true, canIssue: true, canConsume: true, version: 1 }])),
    };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: notifier },
        { provide: ConfirmDialogService, useValue: { confirm: vi.fn(() => of(true)) } },
        { provide: RouPrivilegeAccessService, useValue: { can: () => canSettle } },
      ],
    });
  });

  function create(): WalletSystemAccounts {
    const c = TestBed.runInInjectionContext(() => new WalletSystemAccounts());
    c.ngOnInit();
    return c;
  }

  it('lists only the staff who still hold cash', () => {
    const c = create();

    expect(c.collectors.map((a) => a.ownerId)).toEqual(['agent-7']);
    c.ngOnDestroy();
  });

  it('proposes the whole amount held and refuses more than that', () => {
    const c = create();
    c.startSettle(c.collectors[0]);

    expect(c.settling?.amount).toBe('500.00');
    expect(c.canConfirmSettle).toBe(true);
    c.settling!.amount = '500.01';
    expect(c.canConfirmSettle).toBe(false);
    c.settling!.amount = '0';
    expect(c.canConfirmSettle).toBe(false);
    c.ngOnDestroy();
  });

  it('takes the app from the only enabled app because a cash account is not tied to one', () => {
    const c = create();
    c.startSettle(c.collectors[0]);

    expect(c.settling?.appCode).toBe('MATRIMONY');
    c.settling!.appCode = '';
    expect(c.canConfirmSettle).toBe(false);
    c.ngOnDestroy();
  });

  it('records the handover with its own key and refreshes', () => {
    const c = create();
    c.startSettle(c.collectors[0]);
    c.settling!.amount = '300';

    c.confirmSettle();

    expect(service.settleCash).toHaveBeenCalledTimes(1);
    expect(service.settleCash.mock.calls[0][0]).toEqual({ collectorUserId: 'agent-7', appCode: 'MATRIMONY', amount: { code: 'INR', value: 300 }, note: undefined });
    expect(typeof service.settleCash.mock.calls[0][1]).toBe('string');
    expect(c.settling).toBeNull();
    expect(notifier.success).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('does not open the handover without the privilege', () => {
    canSettle = false;
    const c = create();

    c.startSettle(c.collectors[0]);

    expect(c.settling).toBeNull();
    c.ngOnDestroy();
  });
});
