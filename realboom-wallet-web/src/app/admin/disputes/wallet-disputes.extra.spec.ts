import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletDispute } from '../shared/wallet.models';
import { WalletDisputes } from './wallet-disputes';

const D = { id: 'd1', journalId: 'j1', subjectUserId: 'u1', amount: { code: 'INR', value: 40 } } as WalletDispute;
const APP = { appCode: 'M', enabled: true };

describe('WalletDisputes more behaviour', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}, granted: Set<string> | 'all' = 'all') {
    const h = setupWallet({ disputes: [D], apps: [APP, { appCode: 'OFF', enabled: false }], raiseDispute: {}, resolveDispute: {}, ...methods }, granted);
    const c = build(WalletDisputes);
    c.ngOnInit();
    return { c, h };
  }

  it('shows a load error and lists nothing', () => {
    const { c } = create({ disputes: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('only loads apps for someone who can resolve, and keeps only the enabled ones', () => {
    const { c } = create();
    expect(c.apps).toEqual([APP]);
    c.ngOnDestroy();
    const { c: raiser, h } = create({}, new Set([WALLET_PRIVILEGES.disputeCreate]));
    expect(h.service['apps']).not.toHaveBeenCalled();
    expect(raiser.canResolve).toBe(false);
    raiser.ngOnDestroy();
  });

  it('survives an app list failure', () => {
    const { c } = create({ apps: throwError(() => new Error('x')) });
    expect(c.apps).toEqual([]);
    c.ngOnDestroy();
  });

  it('refuses a malformed amount or a missing privilege when raising', () => {
    const { c, h } = create();
    c.journalId = 'j';
    c.reason = 'r';
    c.amount = '1.234';
    expect(c.canRaiseNow).toBe(false);
    c.raise();
    expect(h.service['raiseDispute']).not.toHaveBeenCalled();
    c.amount = '';
    expect(c.canRaiseNow).toBe(true);
    c.ngOnDestroy();
    const { c: viewer } = create({}, new Set());
    viewer.journalId = 'j';
    viewer.reason = 'r';
    expect(viewer.canRaiseNow).toBe(false);
    viewer.ngOnDestroy();
  });

  it('keeps the form and reports an error when raising fails', () => {
    const { c, h } = create({ raiseDispute: throwError(() => new Error('x')) });
    c.journalId = 'j';
    c.reason = 'r';
    c.raise();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.disputes.raiseError');
    expect(c.journalId).toBe('j');
    expect(c.raising).toBe(false);
    c.ngOnDestroy();
  });

  it('starts a resolution with the only app and the disputed amount, and can cancel it', () => {
    const { c } = create();
    c.startResolve(D);
    expect(c.writeOffApp).toBe('M');
    expect(c.writeOffAmount).toBe('40.00');
    expect(c.outcome).toBe('REJECTED');
    c.cancelResolve();
    expect(c.resolveTarget).toBeNull();
    c.startResolve({ ...D, amount: null } as unknown as WalletDispute);
    expect(c.writeOffAmount).toBe('');
    c.startResolve({ ...D, amount: '7.5' } as unknown as WalletDispute);
    expect(c.writeOffAmount).toBe('7.50');
    c.ngOnDestroy();
  });

  it('does not resolve without a target or a note', () => {
    const { c, h } = create();
    c.resolve();
    c.startResolve(D);
    c.resolve();
    expect(h.service['resolveDispute']).not.toHaveBeenCalled();
    expect(c.canResolveNow).toBe(false);
    c.ngOnDestroy();
  });

  it('reverses a posting only after the confirmation, without app or amount', () => {
    const { c, h } = create();
    c.startResolve(D);
    c.outcome = 'REVERSED';
    c.note = 'duplicate';
    expect(c.needsMoney).toBe(true);
    c.resolve();
    expect(h.confirm.confirm).toHaveBeenCalled();
    expect(h.service['resolveDispute']).toHaveBeenCalledWith('d1', { outcome: 'REVERSED', note: 'duplicate', appCode: '', amount: null });
    expect(h.notifier.success).toHaveBeenCalled();
    expect(c.resolveTarget).toBeNull();
    c.ngOnDestroy();
  });

  it('writes off with the chosen app and amount, and does nothing if the confirmation is declined', () => {
    const { c, h } = create();
    c.startResolve(D);
    c.outcome = 'WRITTEN_OFF';
    c.note = 'lost';
    c.writeOffAmount = '0';
    expect(c.canResolveNow).toBe(false);
    c.writeOffAmount = '12.50';
    h.confirm.confirm.mockReturnValueOnce(of(false));
    c.resolve();
    expect(h.service['resolveDispute']).not.toHaveBeenCalled();
    c.resolve();
    expect(h.service['resolveDispute']).toHaveBeenCalledWith('d1', { outcome: 'WRITTEN_OFF', note: 'lost', appCode: 'M', amount: { code: 'INR', value: 12.5 } });
    c.ngOnDestroy();
  });

  it('cannot reverse a dispute without a posting, nor write off without a person', () => {
    const { c } = create();
    c.startResolve({ ...D, journalId: '' } as WalletDispute);
    c.note = 'n';
    c.outcome = 'REVERSED';
    expect(c.canResolveNow).toBe(false);
    c.startResolve({ ...D, subjectUserId: '' } as WalletDispute);
    c.note = 'n';
    c.outcome = 'WRITTEN_OFF';
    expect(c.canResolveNow).toBe(false);
    c.ngOnDestroy();
  });

  it('reports a failed resolution and keeps the dialog open', () => {
    const { c, h } = create({ resolveDispute: throwError(() => new Error('x')) });
    c.startResolve(D);
    c.note = 'n';
    c.resolve();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.disputes.resolveError');
    expect(c.resolveTarget).toBe(D);
    expect(c.resolving).toBe(false);
    expect(c.trackById(0, D)).toBe('d1');
    c.ngOnDestroy();
  });
});
