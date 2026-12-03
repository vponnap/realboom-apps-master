import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletReports } from './wallet-reports';

const ROW = { appCode: 'M' };
const CELLS = [{ sourceAppCode: 'A', consumingAppCode: 'B', amount: { code: 'INR', value: 5 } }];

describe('WalletReports', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(granted: Set<string> | 'all' = 'all', methods: Record<string, unknown> = {}) {
    const h = setupWallet({ appSummary: [ROW], settlement: CELLS, ...methods }, granted);
    const c = build(WalletReports);
    c.ngOnInit();
    return { c, h };
  }

  it('shows both tabs and loads the first with the default 30-day range', () => {
    const { c, h } = create();
    expect(c.tabs.map((t) => t.id)).toEqual(['appSummary', 'settlement']);
    expect(c.tab).toBe('appSummary');
    expect(h.service['appSummary']).toHaveBeenCalledWith(c.range);
    expect(c.summary).toEqual([ROW]);
    expect(c.lastUpdated).not.toBeNull();
    c.ngOnDestroy();
  });

  it('only offers the tabs the user may open', () => {
    const { c, h } = create(new Set([WALLET_PRIVILEGES.reportSettlement]));
    expect(c.tabs.map((t) => t.id)).toEqual(['settlement']);
    expect(c.tab).toBe('settlement');
    expect(h.service['settlement']).toHaveBeenCalled();
    expect(h.service['appSummary']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('loads nothing when the user may open no tab', () => {
    const { c, h } = create(new Set());
    expect(c.tab).toBeNull();
    expect(h.service['appSummary']).not.toHaveBeenCalled();
    expect(h.service['settlement']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('switches tabs, building the matrix, and ignores re-selecting the current tab', () => {
    const { c, h } = create();
    c.select('appSummary');
    expect(h.service['appSummary']).toHaveBeenCalledTimes(1);
    c.select('settlement');
    expect(c.matrix.grandTotal).toEqual({ code: 'INR', value: 5 });
    expect(h.service['settlement']).toHaveBeenCalledWith(c.range);
    c.ngOnDestroy();
  });

  it('does not call the API for an inverted range', () => {
    const { c, h } = create();
    h.service['appSummary'].mockClear();
    c.range = { from: '2026-02-01', to: '2026-01-01' };
    c.load();
    expect(c.dateError).toBe(true);
    expect(h.service['appSummary']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('shows the error of either report', () => {
    const { c } = create('all', { appSummary: throwError(() => new Error('x')), settlement: throwError(() => new Error('y')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.errorMessage = '';
    c.select('settlement');
    expect(c.errorMessage).toBe('failed');
    c.ngOnDestroy();
  });

  it('treats empty responses as no rows', () => {
    const { c } = create('all', { appSummary: null, settlement: null });
    expect(c.summary).toEqual([]);
    c.select('settlement');
    expect(c.matrix.sources).toEqual([]);
    c.ngOnDestroy();
  });
});
