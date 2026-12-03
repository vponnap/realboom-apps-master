import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { build, pageOf, setupWallet } from '../../../testing/wallet-spec';
import { ReconciliationRun } from '../shared/wallet.models';
import { WalletReconciliation } from './reconciliation';

const CLEAN = { runId: 'r1', mismatches: [] } as unknown as ReconciliationRun;
const BAD = { runId: 'r2', mismatches: [{}] } as unknown as ReconciliationRun;

describe('WalletReconciliation', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}) {
    const h = setupWallet({ reconciliationRuns: pageOf([CLEAN, BAD], 9), ...methods });
    const c = build(WalletReconciliation);
    c.ngOnInit();
    return { c, h };
  }

  it('loads the first page of runs', () => {
    const { c, h } = create();
    expect(h.service['reconciliationRuns']).toHaveBeenCalledWith(1, 20);
    expect(c.rows).toHaveLength(2);
    expect(c.total).toBe(9);
    expect(c.trackById(0, BAD)).toBe('r2');
    c.ngOnDestroy();
  });

  it('shows a load error', () => {
    const { c, h } = create({ reconciliationRuns: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(h.errors.messageFor).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.reconciliation.loadError');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('pages and resizes', () => {
    const { c, h } = create();
    c.onPage(2);
    expect(h.service['reconciliationRuns']).toHaveBeenLastCalledWith(2, 20);
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(h.service['reconciliationRuns']).toHaveBeenLastCalledWith(1, 50);
    c.ngOnDestroy();
  });

  it('expands only runs that have mismatches, and collapses them again', () => {
    const { c } = create();
    expect(c.canExpand(CLEAN)).toBe(false);
    expect(c.canExpand(BAD)).toBe(true);
    c.toggle(CLEAN);
    expect(c.expanded.size).toBe(0);
    c.toggle(BAD);
    expect(c.expanded.has('r2')).toBe(true);
    c.toggle(BAD);
    expect(c.expanded.has('r2')).toBe(false);
    c.ngOnDestroy();
  });
});
