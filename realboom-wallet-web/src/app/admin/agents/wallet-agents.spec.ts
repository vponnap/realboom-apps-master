import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { throwError } from 'rxjs';
import { vi } from 'vitest';
import { build, pageOf, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { AccountView } from '../shared/wallet.models';
import { WalletAgents } from './wallet-agents';

const ROW = { accountId: 'a1', ownerId: 'agent1' } as AccountView;
const APP = { appCode: 'M', displayName: 'M', enabled: true, canIssue: true };

describe('WalletAgents', () => {
  const route = {};
  let router: { navigate: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    vi.useFakeTimers();
    router = { navigate: vi.fn(() => Promise.resolve(true)) };
  });
  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  function create(granted: Set<string> | 'all' = 'all', methods: Record<string, unknown> = {}) {
    const h = setupWallet({ accounts: pageOf([ROW], 12), apps: [APP], ...methods }, granted, [
      { provide: Router, useValue: router },
      { provide: ActivatedRoute, useValue: route },
    ]);
    const c = build(WalletAgents);
    c.ngOnInit();
    return { c, h };
  }

  it('lists AGENT_FLOAT accounts and the apps', () => {
    const { c, h } = create();
    expect(h.service['accounts']).toHaveBeenCalledWith(1, 20, { type: 'AGENT_FLOAT', ownerId: '', status: '' });
    expect(c.rows).toEqual([ROW]);
    expect(c.total).toBe(12);
    expect(c.apps).toEqual([APP]);
    expect(c.trackById(0, ROW)).toBe('a1');
    c.ngOnDestroy();
  });

  it('skips the app list without the privilege and survives its failure', () => {
    const { c, h } = create(new Set([WALLET_PRIVILEGES.accountList]));
    expect(h.service['apps']).not.toHaveBeenCalled();
    c.ngOnDestroy();
    const { c: failing } = create('all', { apps: throwError(() => new Error('x')) });
    expect(failing.apps).toEqual([]);
    failing.ngOnDestroy();
  });

  it('shows a load error', () => {
    const { c } = create('all', { accounts: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('debounces the owner search and reloads once from page one', () => {
    const { c, h } = create();
    c.page = 5;
    c.ownerId = 'ag';
    c.onSearchInput(' ag ');
    c.onSearchInput('ag');
    expect(h.service['accounts']).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(400);
    expect(h.service['accounts']).toHaveBeenCalledTimes(2);
    expect(c.page).toBe(1);
    c.ngOnDestroy();
  });

  it('resets and pages', () => {
    const { c, h } = create();
    c.ownerId = 'x';
    c.status = 'FROZEN' as never;
    c.reset();
    expect(c.ownerId).toBe('');
    expect(c.status).toBe('');
    c.onPage(2);
    expect(h.service['accounts']).toHaveBeenLastCalledWith(2, 20, expect.objectContaining({ type: 'AGENT_FLOAT' }));
    c.onPageSize(100);
    expect(c.page).toBe(1);
    expect(c.pageSize).toBe(100);
    c.ngOnDestroy();
  });

  it('opens the agent wallet only with the wallet-read privilege', () => {
    const { c } = create();
    c.open(ROW);
    expect(router.navigate).toHaveBeenCalledWith(['agent1'], { relativeTo: route });
    c.ngOnDestroy();
    router.navigate.mockClear();
    const { c: viewer } = create(new Set([WALLET_PRIVILEGES.accountList]));
    viewer.open(ROW);
    expect(router.navigate).not.toHaveBeenCalled();
    viewer.ngOnDestroy();
  });

  it('opens an action, closes it, and reloads when it is done', () => {
    const { c, h } = create();
    c.openAction(ROW, 'topup' as never);
    expect(c.actionTarget).toBe(ROW);
    expect(c.activeAction).toBe('topup');
    c.onActionDone();
    expect(c.actionTarget).toBeNull();
    expect(c.activeAction).toBeNull();
    expect(h.service['accounts']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });
});
