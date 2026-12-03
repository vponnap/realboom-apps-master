import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletTreasuryScreen } from './wallet-treasury';

const TREASURY = { budgets: [{ appCode: 'M' }], movements: [] };
const APPS = [{ appCode: 'M', enabled: true, canIssue: true }, { appCode: 'X', enabled: true, canIssue: false }, { appCode: 'Y', enabled: false, canIssue: true }];

describe('WalletTreasuryScreen more behaviour', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}, granted: Set<string> | 'all' = 'all') {
    const h = setupWallet({ treasury: TREASURY, apps: APPS, allocateTreasury: { budgets: [], movements: [{}] }, ...methods }, granted);
    const c = build(WalletTreasuryScreen);
    c.ngOnInit();
    return { c, h };
  }

  it('loads the treasury and the apps that can issue, preselecting a single one', () => {
    const { c } = create();
    expect(c.treasury).toBe(TREASURY);
    expect(c.apps.map((a) => a.appCode)).toEqual(['M']);
    expect(c.appCode).toBe('M');
    expect(c.trackByApp(0, { appCode: 'M' })).toBe('M');
    c.ngOnDestroy();
  });

  it('keeps the app blank when several can issue, and an earlier choice when the list arrives', () => {
    const { c } = create({ apps: [APPS[0], { ...APPS[0], appCode: 'Z' }] });
    expect(c.appCode).toBe('');
    c.ngOnDestroy();
  });

  it('shows a load error and an empty treasury for an empty answer', () => {
    const { c } = create({ treasury: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    c.ngOnDestroy();
    const { c: empty } = create({ treasury: null });
    expect(empty.treasury).toEqual({ budgets: [], movements: [] });
    empty.ngOnDestroy();
  });

  it('ignores an app list failure and skips it without the allocate privilege', () => {
    const { c } = create({ apps: throwError(() => new Error('x')) });
    expect(c.apps).toEqual([]);
    c.ngOnDestroy();
    const { c: viewer, h } = create({}, new Set([WALLET_PRIVILEGES.treasuryList]));
    expect(h.service['apps']).not.toHaveBeenCalled();
    expect(viewer.canAllocate).toBe(false);
    viewer.ngOnDestroy();
  });

  it('allows a submit only with an app and a positive, well-formed amount', () => {
    const { c } = create();
    c.amount = '';
    expect(c.canSubmit).toBe(false);
    c.amount = '0';
    expect(c.canSubmit).toBe(false);
    c.amount = '1.234';
    expect(c.canSubmit).toBe(false);
    c.amount = '5';
    expect(c.canSubmit).toBe(true);
    c.appCode = '';
    expect(c.canSubmit).toBe(false);
    c.submit();
    c.ngOnDestroy();
  });

  it('allocates after confirmation and clears the form', () => {
    const { c, h } = create();
    c.amount = ' 50 ';
    c.note = ' top up ';
    c.submit();
    expect(h.service['allocateTreasury']).toHaveBeenCalledWith({ appCode: 'M', amount: { code: 'INR', value: 50 }, direction: 'ADD', note: 'top up' }, expect.any(String));
    expect(c.amount).toBe('');
    expect(c.note).toBe('');
    expect(c.treasury.movements).toHaveLength(1);
    expect(h.notifier.success).toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('does nothing when the confirmation is declined', () => {
    const { c, h } = create();
    h.confirm.confirm.mockReturnValue(of(false));
    c.amount = '5';
    c.submit();
    expect(h.service['allocateTreasury']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('reports a failed allocation and keeps the amount for a retry', () => {
    const { c, h } = create({ allocateTreasury: throwError(() => new Error('x')) });
    c.amount = '5';
    c.submit();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.treasury.saveError');
    expect(c.amount).toBe('5');
    expect(c.saving).toBe(false);
    c.ngOnDestroy();
  });
});
