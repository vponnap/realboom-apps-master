import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { JournalDetail } from '../shared/wallet.models';
import { WalletJournalDetail } from './journal-detail';

const J = {
  journalId: 'j1', journalType: 'GRANT', status: 'POSTED', appCode: 'M', totalAmount: { code: 'INR', value: 1500 }, postedAt: '2026-01-01T00:00:00Z',
  subjectUserId: 'u', initiatedByUserId: 'a', initiatedByRole: 'ADMIN', referenceType: 'ORDER', referenceId: 'o1', description: 'd',
  idempotencyKey: 'k', correlationId: 'c', lines: [],
} as unknown as JournalDetail;

describe('WalletJournalDetail more behaviour', () => {
  let router: { navigate: ReturnType<typeof vi.fn> };
  let params$: Subject<ReturnType<typeof convertToParamMap>>;

  beforeEach(() => {
    router = { navigate: vi.fn(() => Promise.resolve(true)) };
    params$ = new Subject();
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}, granted: Set<string> | 'all' = 'all') {
    const h = setupWallet({ journal: J, reverse: { journalId: 'j2' }, ...methods }, granted, [
      { provide: Router, useValue: router },
      { provide: ActivatedRoute, useValue: { paramMap: params$ } },
      { provide: RouTimezoneService, useValue: { formatLocale: () => 'FORMATTED' } },
    ]);
    const c = build(WalletJournalDetail);
    c.ngOnInit();
    return { c, h };
  }

  it('loads the journal named in the route, and shows a failure', () => {
    const { c, h } = create();
    params$.next(convertToParamMap({ journalId: 'j1' }));
    expect(h.service['journal']).toHaveBeenCalledWith('j1');
    expect(c.journal).toBe(J);
    c.ngOnDestroy();
    const { c: failing } = create({ journal: throwError(() => new Error('x')) });
    params$.next(convertToParamMap({ journalId: 'j1' }));
    expect(failing.errorMessage).toBe('failed');
    expect(failing.loading).toBe(false);
    failing.ngOnDestroy();
  });

  it('does not fetch without the read privilege or without an id', () => {
    const { c, h } = create({}, new Set());
    params$.next(convertToParamMap({ journalId: 'j1' }));
    expect(c.canRead).toBe(false);
    expect(h.service['journal']).not.toHaveBeenCalled();
    c.ngOnDestroy();
    const { c: blank, h: h2 } = create();
    params$.next(convertToParamMap({}));
    expect(blank.journalId).toBe('');
    expect(h2.service['journal']).not.toHaveBeenCalled();
    blank.ngOnDestroy();
  });

  it('goes back to the list', () => {
    const { c } = create();
    c.back();
    expect(router.navigate).toHaveBeenCalledWith(['..'], { relativeTo: expect.anything() });
    c.ngOnDestroy();
  });

  it('offers reverse only on a posted, non-reversal journal and with the privilege', () => {
    const { c } = create();
    expect(c.canReverse(null)).toBe(false);
    expect(c.canReverse(J)).toBe(true);
    expect(c.canReverse({ ...J, status: 'REVERSED' } as JournalDetail)).toBe(false);
    expect(c.canReverse({ ...J, journalType: 'REVERSAL' } as JournalDetail)).toBe(false);
    c.ngOnDestroy();
    const { c: viewer } = create({}, new Set([WALLET_PRIVILEGES.journalRead]));
    expect(viewer.canReverse(J)).toBe(false);
    viewer.ngOnDestroy();
  });

  it('reverses with the typed reason and opens the reversal', () => {
    const { c, h } = create();
    params$.next(convertToParamMap({ journalId: 'j1' }));
    c.reverse();
    expect(h.service['reverse']).toHaveBeenCalledWith('j1', { reason: 'because' }, expect.any(String));
    expect(h.notifier.success).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['..', 'j2'], { relativeTo: expect.anything() });
    c.ngOnDestroy();
  });

  it('does nothing without a journal, while reversing, or when the dialog is cancelled', () => {
    const { c, h } = create();
    c.reverse();
    expect(h.confirm.confirmWithReason).not.toHaveBeenCalled();
    params$.next(convertToParamMap({ journalId: 'j1' }));
    c.reversing = true;
    c.reverse();
    expect(h.confirm.confirmWithReason).not.toHaveBeenCalled();
    c.reversing = false;
    h.confirm.confirmWithReason.mockReturnValue(of(null));
    c.reverse();
    expect(h.service['reverse']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('reports a failed reversal', () => {
    const { c, h } = create({ reverse: throwError(() => new Error('x')) });
    params$.next(convertToParamMap({ journalId: 'j1' }));
    c.reverse();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.journal.reverseError');
    expect(c.reversing).toBe(false);
    c.ngOnDestroy();
  });

  it('summarises the journal for the key/value list', () => {
    const { c } = create();
    const items = c.summary(J);
    expect(items).toHaveLength(12);
    expect(items.find((i) => i.labelKey === 'adminWallet.fields.postedAt')?.value).toBe('FORMATTED');
    expect(items.find((i) => i.labelKey === 'adminWallet.fields.amount')?.value).toBe('1,500.00');
    expect(items.find((i) => i.labelKey === 'adminWallet.fields.initiatedBy')?.value).toBe('a (ADMIN)');
    expect(items.find((i) => i.labelKey === 'adminWallet.fields.reference')?.value).toBe('ORDER o1');
    expect(items.find((i) => i.labelKey === 'walletAdminShared.fields.status')?.tone).toBeTruthy();
    const odd = c.summary({ ...J, status: 'ODD' } as unknown as JournalDetail);
    expect(odd.find((i) => i.labelKey === 'walletAdminShared.fields.status')?.tone).toBe('neutral');
    expect(c.sentence(J).key).toEqual(expect.any(String));
    c.ngOnDestroy();
  });
});
