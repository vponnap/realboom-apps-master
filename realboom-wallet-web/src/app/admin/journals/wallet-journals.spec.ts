import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { throwError } from 'rxjs';
import { vi } from 'vitest';
import { build, pageOf, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { JournalView } from '../shared/wallet.models';
import { WalletJournals } from './wallet-journals';
import { emptyJournalFilter } from './wallet-journals.constants';

const J = { journalId: 'j1', type: 'GRANT', appCode: 'M', totalAmount: { code: 'INR', value: 10 } } as unknown as JournalView;

describe('WalletJournals', () => {
  const route = {};
  let router: { navigate: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    router = { navigate: vi.fn(() => Promise.resolve(true)) };
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(granted: Set<string> | 'all' = 'all', methods: Record<string, unknown> = {}) {
    const h = setupWallet({ journals: pageOf([J], 5), apps: [{ appCode: 'M' }], ...methods }, granted, [
      { provide: Router, useValue: router },
      { provide: ActivatedRoute, useValue: route },
    ]);
    const c = build(WalletJournals);
    c.ngOnInit();
    return { c, h };
  }

  it('loads the first page and the apps', () => {
    const { c, h } = create();
    expect(h.service['journals']).toHaveBeenCalledWith(1, 20, c.filter);
    expect(c.rows).toEqual([J]);
    expect(c.total).toBe(5);
    expect(c.apps).toHaveLength(1);
    expect(c.trackById(0, J)).toBe('j1');
    c.ngOnDestroy();
  });

  it('does not load apps without the privilege, and tolerates app failure', () => {
    const { c, h } = create(new Set([WALLET_PRIVILEGES.journalList]));
    expect(h.service['apps']).not.toHaveBeenCalled();
    expect(c.canOpenDetail).toBe(false);
    c.ngOnDestroy();
    const { c: failing } = create('all', { apps: throwError(() => new Error('x')) });
    expect(failing.apps).toEqual([]);
    failing.ngOnDestroy();
  });

  it('flags an inverted date range and does not call the API', () => {
    const { c, h } = create();
    h.service['journals'].mockClear();
    c.filter.from = '2026-02-01';
    c.filter.to = '2026-01-01';
    c.apply();
    expect(c.dateError).toBe(true);
    expect(h.service['journals']).not.toHaveBeenCalled();
    c.filter.to = '2026-03-01';
    c.apply();
    expect(c.dateError).toBe(false);
    expect(h.service['journals']).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('shows a load error', () => {
    const { c } = create('all', { journals: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('resets the filter and pages', () => {
    const { c, h } = create();
    c.filter.user = 'u';
    c.reset();
    expect(c.filter).toEqual(emptyJournalFilter());
    c.onPage(3);
    expect(h.service['journals']).toHaveBeenLastCalledWith(3, 20, c.filter);
    c.onPageSize(50);
    expect(c.page).toBe(1);
    c.ngOnDestroy();
  });

  it('opens the detail only with the journal-read privilege', () => {
    const { c } = create();
    c.open(J);
    expect(router.navigate).toHaveBeenCalledWith(['j1'], { relativeTo: route });
    c.ngOnDestroy();
    router.navigate.mockClear();
    const { c: viewer } = create(new Set([WALLET_PRIVILEGES.journalList]));
    viewer.open(J);
    expect(router.navigate).not.toHaveBeenCalled();
    viewer.ngOnDestroy();
  });

  it('describes a journal as a translatable sentence', () => {
    const { c } = create();
    const s = c.sentence(J);
    expect(s.key).toEqual(expect.any(String));
    expect(s.params).toBeTypeOf('object');
    c.ngOnDestroy();
  });
});
