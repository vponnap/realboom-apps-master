import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { PrivilegeService } from '../../core/services/privilege.service';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { ADMIN_WALLET_PERMISSIONS, OVERVIEW_TILES } from '../shared/wallet.constants';
import { WalletOverview } from './wallet-overview';

const DATA = { totalLiability: { code: 'INR', value: 10 }, customerOutstanding: { code: 'INR', value: 4 }, customerCount: 7, perApp: [] };

describe('WalletOverview', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}, canOpen = true) {
    const asked: string[] = [];
    const h = setupWallet({ overview: DATA, ...methods }, 'all', [
      { provide: PrivilegeService, useValue: { canAccess: (key: string) => (asked.push(key), canOpen) } },
    ]);
    const c = build(WalletOverview);
    c.ngOnInit();
    return { c, h, asked };
  }

  it('loads the overview and stamps the time', () => {
    const { c, h } = create();
    expect(h.service['overview']).toHaveBeenCalledTimes(1);
    expect(c.data).toBe(DATA);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    c.ngOnDestroy();
  });

  it('shows a translated error and keeps no data when loading fails', () => {
    const { c, h } = create({ overview: throwError(() => new Error('x')) });
    expect(c.data).toBeNull();
    expect(c.errorMessage).toBe('failed');
    expect(h.errors.messageFor).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.overview.loadError');
    c.ngOnDestroy();
  });

  it('links to reconciliation only for someone who may open that screen', () => {
    const allowed = create({}, true);
    expect(allowed.c.canOpenReconciliation).toBe(true);
    expect(allowed.asked).toEqual([ADMIN_WALLET_PERMISSIONS.reconciliation]);
    allowed.c.ngOnDestroy();
    const denied = create({}, false);
    expect(denied.c.canOpenReconciliation).toBe(false);
    denied.c.ngOnDestroy();
  });

  it('reads each tile from its field and tracks apps by code', () => {
    const { c } = create();
    const liability = OVERVIEW_TILES.find((t) => t.field === 'totalLiability')!;
    const count = OVERVIEW_TILES.find((t) => t.field === 'customerCount')!;
    expect(c.tileValue(liability, DATA as never)).toEqual({ code: 'INR', value: 10 });
    expect(c.tileValue(count, DATA as never)).toBe(7);
    expect(c.tileCount(count, DATA as never)).toBe(7);
    expect(c.tileCount(liability, DATA as never)).toBe(0);
    expect(c.trackByApp(0, { appCode: 'M' } as never)).toBe('M');
    c.ngOnDestroy();
  });

  it('reloads on demand', () => {
    const { c, h } = create();
    c.load();
    expect(h.service['overview']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });
});
