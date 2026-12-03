import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletDepartmentFunding } from './wallet-department-funding';

const HEADS = [
  { unitId: 'u1', unitCode: 'TECH', unitName: 'Technology', userId: 'user-asha', headName: 'Asha' },
  { unitId: 'u2', unitCode: 'SALES', unitName: 'Sales', userId: 'user-ravi', headName: 'Ravi' },
];
const APPS = [
  { appCode: 'MATRIMONY', displayName: 'Matrimony', enabled: true, canIssue: true, canConsume: true, version: 1 },
  { appCode: 'FOOD', displayName: 'Food', enabled: true, canIssue: false, canConsume: true, version: 1 },
];

describe('WalletDepartmentFunding', () => {
  let canGrant: boolean;
  let service: { departmentHeads: ReturnType<typeof vi.fn>; apps: ReturnType<typeof vi.fn>; grant: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    canGrant = true;
    service = { departmentHeads: vi.fn(() => of(HEADS)), apps: vi.fn(() => of(APPS)), grant: vi.fn(() => of({})) };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: notifier },
        { provide: ConfirmDialogService, useValue: { confirm: vi.fn(() => of(true)) } },
        { provide: RouPrivilegeAccessService, useValue: { can: () => canGrant } },
      ],
    });
  });

  function create(): WalletDepartmentFunding {
    const c = TestBed.runInInjectionContext(() => new WalletDepartmentFunding());
    c.ngOnInit();
    return c;
  }

  it('lists the heads and offers only the apps that may issue credits', () => {
    const c = create();

    expect(c.rows.map((r) => r.head.unitCode)).toEqual(['TECH', 'SALES']);
    expect(c.apps.map((a) => a.appCode)).toEqual(['MATRIMONY']);
    expect(c.appCode).toBe('MATRIMONY');
    c.ngOnDestroy();
  });

  it('needs an app, a reason and a valid amount for every selected head', () => {
    const c = create();
    c.rows[0].selected = true;

    expect(c.canSubmit).toBe(false);
    c.reason = 'Q4 float';
    c.rows[0].amount = '500.00';
    expect(c.canSubmit).toBe(true);
    c.rows[0].amount = '0';
    expect(c.canSubmit).toBe(false);
    c.ngOnDestroy();
  });

  it('puts the same amount on every selected head', () => {
    const c = create();
    c.toggleAll(true);
    c.sameAmount = '250';

    c.applySameAmount();

    expect(c.rows.map((r) => r.amount)).toEqual(['250.00', '250.00']);
    expect(c.total).toEqual({ code: 'INR', value: 500 });
    c.ngOnDestroy();
  });

  it('grants each selected head with their own key and marks them done', () => {
    const c = create();
    c.toggleAll(true);
    c.rows[0].amount = '100';
    c.rows[1].amount = '200';
    c.reason = 'Q4 float';

    c.submit();

    expect(service.grant).toHaveBeenCalledTimes(2);
    expect(service.grant.mock.calls[0][0]).toEqual({ userId: 'user-asha', amount: { code: 'INR', value: 100 }, appCode: 'MATRIMONY', reason: 'Q4 float' });
    expect(service.grant.mock.calls[0][1]).not.toEqual(service.grant.mock.calls[1][1]);
    expect(TestBed.inject(ConfirmDialogService).confirm).toHaveBeenCalledWith(expect.objectContaining({ params: expect.objectContaining({ total: '300.00', count: 2 }) }));
    expect(c.rows.every((r) => r.status === 'done')).toBe(true);
    expect(notifier.success).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('keeps going when one head fails and leaves that head selected for a retry', () => {
    service.grant.mockReturnValueOnce(throwError(() => new Error('boom'))).mockReturnValueOnce(of({}));
    const c = create();
    c.toggleAll(true);
    c.rows[0].amount = '100';
    c.rows[1].amount = '200';
    c.reason = 'Q4 float';

    c.submit();

    expect(c.rows[0].status).toBe('failed');
    expect(c.rows[0].selected).toBe(true);
    expect(c.rows[1].status).toBe('done');
    c.ngOnDestroy();
  });

  it('cannot submit without the grant privilege', () => {
    canGrant = false;
    const c = create();
    c.toggleAll(true);
    c.reason = 'x';
    c.rows.forEach((r) => (r.amount = '10'));

    expect(c.canSubmit).toBe(false);
    c.ngOnDestroy();
  });
});
