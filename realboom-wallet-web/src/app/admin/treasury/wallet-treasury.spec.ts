import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletTreasuryScreen } from './wallet-treasury';

const TREASURY = { budgets: [{ appCode: 'MATRIMONY', balance: { code: 'INR', value: 100 }, updatedAt: '2026-10-01T00:00:00Z' }], movements: [] };
const APPS = [
  { appCode: 'MATRIMONY', displayName: 'Matrimony', enabled: true, canIssue: true, canConsume: true, version: 1 },
  { appCode: 'FOOD', displayName: 'Food', enabled: true, canIssue: false, canConsume: true, version: 1 },
];

describe('WalletTreasuryScreen', () => {
  let can: boolean;
  let confirmed: boolean;
  let service: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    can = true;
    confirmed = true;
    service = { treasury: vi.fn(() => of(TREASURY)), apps: vi.fn(() => of(APPS)), allocateTreasury: vi.fn(() => of(TREASURY)) };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: { success: vi.fn() } },
        { provide: ConfirmDialogService, useValue: { confirm: vi.fn(() => of(confirmed)) } },
        { provide: RouPrivilegeAccessService, useValue: { can: () => can } },
      ],
    });
  });

  function create(): WalletTreasuryScreen {
    const c = TestBed.runInInjectionContext(() => new WalletTreasuryScreen());
    c.ngOnInit();
    return c;
  }

  it('shows the budgets and offers only apps that may issue credits', () => {
    const c = create();
    expect(c.treasury.budgets).toHaveLength(1);
    expect(c.apps.map((a) => a.appCode)).toEqual(['MATRIMONY']);
    expect(c.appCode).toBe('MATRIMONY');
    c.ngOnDestroy();
  });

  it('does not load the apps without the allocation privilege', () => {
    can = false;
    const c = create();
    expect(service['apps']).not.toHaveBeenCalled();
    expect(c.canSubmit).toBe(false);
    c.ngOnDestroy();
  });

  it('needs a valid positive amount', () => {
    const c = create();
    c.amount = '';
    expect(c.canSubmit).toBe(false);
    c.amount = '12.345';
    expect(c.canSubmit).toBe(false);
    c.amount = '0';
    expect(c.canSubmit).toBe(false);
    c.amount = '250.5';
    expect(c.canSubmit).toBe(true);
    c.ngOnDestroy();
  });

  it('allocates after confirmation with a safety key, and clears the form', () => {
    const c = create();
    c.amount = '250';
    c.note = ' yearly ';
    c.submit();
    const [body, key] = service['allocateTreasury'].mock.calls[0];
    expect(body).toEqual({ appCode: 'MATRIMONY', amount: { code: 'INR', value: 250 }, direction: 'ADD', note: 'yearly' });
    expect(key).toBeTruthy();
    expect(c.amount).toBe('');
    c.ngOnDestroy();
  });

  it('does nothing when the confirmation is declined', () => {
    confirmed = false;
    const c = create();
    c.amount = '10';
    c.submit();
    expect(service['allocateTreasury']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });
});
