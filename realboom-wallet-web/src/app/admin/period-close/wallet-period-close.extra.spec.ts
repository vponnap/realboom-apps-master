import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WalletPeriodClose } from '../shared/wallet.models';
import { WalletPeriodCloseScreen } from './wallet-period-close';

const CLOSE = { id: 'p1' } as WalletPeriodClose;

describe('WalletPeriodCloseScreen more behaviour', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}) {
    const h = setupWallet({ periodCloses: [CLOSE], closePeriod: {}, ...methods });
    const c = build(WalletPeriodCloseScreen);
    c.ngOnInit();
    return { c, h };
  }

  it('shows a load error', () => {
    const { c } = create({ periodCloses: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('keeps the day the person picked when it reloads', () => {
    const { c } = create();
    c.periodEnd = '2020-01-01';
    c.load();
    expect(c.periodEnd).toBe('2020-01-01');
    c.ngOnDestroy();
  });

  it('closes with a trimmed note and resets the form', () => {
    const { c, h } = create();
    c.note = ' month end ';
    c.submit();
    expect(h.service['closePeriod']).toHaveBeenCalledWith({ periodEnd: c.maxDay, note: 'month end' });
    expect(c.note).toBe('');
    expect(c.closing).toBe(false);
    c.ngOnDestroy();
  });

  it('reports a failed close', () => {
    const { c, h } = create({ closePeriod: throwError(() => new Error('x')) });
    c.submit();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.periodClose.closeError');
    expect(c.closing).toBe(false);
    c.ngOnDestroy();
  });

  it('expands and collapses a close and tracks by id', () => {
    const { c } = create();
    c.toggle(CLOSE);
    expect(c.expanded.has('p1')).toBe(true);
    c.toggle(CLOSE);
    expect(c.expanded.has('p1')).toBe(false);
    expect(c.trackById(0, CLOSE)).toBe('p1');
    c.ngOnDestroy();
  });
});
