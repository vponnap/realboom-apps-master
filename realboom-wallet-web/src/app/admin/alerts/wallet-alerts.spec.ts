import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletAlerts } from './wallet-alerts';

const ALERT = { id: 'a1', type: 'LOW_FLOAT', appCode: 'MATRIMONY', subjectRef: 'u1', amount: { code: 'INR', value: 50 }, message: 'm', status: 'OPEN', createdAt: '2026-10-01T00:00:00Z', notified: true, acknowledgedBy: null, acknowledgedAt: null };
const SETTINGS = { enabled: true, recipients: ['ops@example.com'], lowFloatThreshold: { code: 'INR', value: 100 }, largeTransferThreshold: null };

describe('WalletAlerts', () => {
  let can: boolean;
  let service: Record<string, ReturnType<typeof vi.fn>>;
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    can = true;
    service = {
      alerts: vi.fn(() => of({ open: 1, alerts: [ALERT] })),
      alertSettings: vi.fn(() => of(SETTINGS)),
      saveAlertSettings: vi.fn(() => of(SETTINGS)),
      acknowledgeAlert: vi.fn(() => of({})),
    };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: { can: () => can } },
      ],
    });
  });

  function create(): WalletAlerts {
    const c = TestBed.runInInjectionContext(() => new WalletAlerts());
    c.ngOnInit();
    return c;
  }

  it('loads the open alerts and the settings', () => {
    const c = create();
    expect(service['alerts']).toHaveBeenCalledWith('OPEN');
    expect(c.alerts).toHaveLength(1);
    expect(c.open).toBe(1);
    expect(c.recipientsText).toBe('ops@example.com');
    expect(c.lowFloat).toBe('100.00');
    c.ngOnDestroy();
  });

  it('does not read the settings without the privilege', () => {
    can = false;
    const c = create();
    expect(service['alertSettings']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('refuses a bad email or amount before saving', () => {
    const c = create();
    c.recipientsText = 'ops@example.com, nope';
    expect(c.invalidRecipient).toBe('nope');
    expect(c.canSave).toBe(false);
    c.recipientsText = 'a@b.co; c@d.co';
    c.lowFloat = '-5';
    expect(c.canSave).toBe(false);
    c.lowFloat = '';
    c.large = '1000.50';
    expect(c.canSave).toBe(true);
    c.ngOnDestroy();
  });

  it('shows a legacy decimal-string threshold as editable text', () => {
    service['alertSettings'].mockReturnValue(of({ ...SETTINGS, lowFloatThreshold: '20.5', largeTransferThreshold: { code: 'INR', value: 1000 } }));
    const c = create();
    expect(c.lowFloat).toBe('20.50');
    expect(c.large).toBe('1000.00');
    c.ngOnDestroy();
  });

  it('saves the settings as typed, amounts as { code, value } and a blank one as off (null)', () => {
    const c = create();
    c.recipientsText = 'a@b.co\nc@d.co';
    c.lowFloat = '75';
    c.large = '';
    c.save();
    expect(service['saveAlertSettings']).toHaveBeenCalledWith({
      enabled: true, recipients: ['a@b.co', 'c@d.co'], lowFloatThreshold: { code: 'INR', value: 75 }, largeTransferThreshold: null,
    });
    expect(notifier.success).toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('acknowledges an alert and reloads', () => {
    const c = create();
    c.acknowledge(c.alerts[0]);
    expect(service['acknowledgeAlert']).toHaveBeenCalledWith('a1');
    expect(service['alerts']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });
});
