import { TestBed } from '@angular/core/testing';
import { throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WALLET_PRIVILEGES } from '../shared/wallet.constants';
import { WalletAlerts } from './wallet-alerts';
import { ALERT_RECIPIENTS_MAX } from './wallet-alerts.constants';

const SETTINGS = { enabled: true, recipients: null, lowFloatThreshold: null, largeTransferThreshold: null };

describe('WalletAlerts more behaviour', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}, granted: Set<string> | 'all' = 'all') {
    const h = setupWallet({ alerts: { open: 1, alerts: [{ id: 'a1' }] }, alertSettings: SETTINGS, saveAlertSettings: SETTINGS, acknowledgeAlert: {}, ...methods }, granted);
    const c = build(WalletAlerts);
    c.ngOnInit();
    return { c, h };
  }

  it('shows a load error and empty lists for an empty answer', () => {
    const { c } = create({ alerts: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
    const { c: empty } = create({ alerts: null });
    expect(empty.alerts).toEqual([]);
    expect(empty.open).toBe(0);
    empty.ngOnDestroy();
  });

  it('tolerates settings without recipients or thresholds', () => {
    const { c } = create();
    expect(c.recipientsText).toBe('');
    expect(c.lowFloat).toBe('');
    expect(c.large).toBe('');
    expect(c.trackById(0, { id: 'a1' } as never)).toBe('a1');
    c.ngOnDestroy();
  });

  it('shows a settings error', () => {
    const { c } = create({ alertSettings: throwError(() => new Error('x')) });
    expect(c.settingsError).toBe('failed');
    c.ngOnDestroy();
  });

  it('refuses to save too many recipients or without the privilege', () => {
    const { c, h } = create();
    c.recipientsText = Array.from({ length: ALERT_RECIPIENTS_MAX + 1 }, (_, i) => `u${i}@x.io`).join(',');
    expect(c.canSave).toBe(false);
    c.save();
    expect(h.service['saveAlertSettings']).not.toHaveBeenCalled();
    c.ngOnDestroy();
    const { c: viewer } = create({}, new Set([WALLET_PRIVILEGES.alertSettingsRead]));
    expect(viewer.canSave).toBe(false);
    viewer.ngOnDestroy();
  });

  it('reports a failed save and a failed acknowledgement', () => {
    const { c, h } = create({ saveAlertSettings: throwError(() => new Error('x')), acknowledgeAlert: throwError(() => new Error('y')) });
    c.save();
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.alerts.saveError');
    expect(c.saving).toBe(false);
    c.acknowledge({ id: 'a1' } as never);
    expect(h.errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminWallet.alerts.ackError');
    c.ngOnDestroy();
  });

  it('accepts amounts with up to two decimals only', () => {
    const { c } = create();
    c.lowFloat = '10.255';
    expect(c.canSave).toBe(false);
    c.lowFloat = '10.25';
    expect(c.canSave).toBe(true);
    c.lowFloat = '0';
    expect(c.canSave).toBe(false);
    c.ngOnDestroy();
  });
});
