import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { WalletAdminService } from '../wallet-admin.service';
import { WalletErrorService } from '../wallet-error.service';
import { AccountView, WalletApp } from '../wallet.models';
import { WalletValueForm } from './value-form';
import { WalletValueAction } from './value-form.constants';

const ACCT = (id: string) => ({ accountId: id }) as AccountView;
const APP = (appCode: string, over: Partial<WalletApp> = {}) => ({ appCode, enabled: true, canIssue: true, ...over }) as WalletApp;

describe('WalletValueForm more behaviour', () => {
  let service: Record<string, ReturnType<typeof vi.fn>>;
  let errors: { notify: ReturnType<typeof vi.fn>; codeOf: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    service = {
      grant: vi.fn(() => of({})), floatTopup: vi.fn(() => of({})), adjust: vi.fn(() => of({})), setCreditLimit: vi.fn(() => of({})),
      requestGrantApproval: vi.fn(() => of({})), requestFloatApproval: vi.fn(() => of({})), requestAdjustmentApproval: vi.fn(() => of({})),
    };
    errors = { notify: vi.fn(), codeOf: vi.fn(() => undefined) };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: errors },
        { provide: RouNotificationService, useValue: notifier },
      ],
    });
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(action: WalletValueAction, setup: (c: WalletValueForm) => void = () => undefined): WalletValueForm {
    const c = TestBed.runInInjectionContext(() => new WalletValueForm());
    c.action = action;
    c.userId = 'u1';
    setup(c);
    c.ngOnChanges();
    return c;
  }

  it('offers only enabled issuing apps for a grant, and any enabled app for an adjustment', () => {
    const apps = [APP('A'), APP('B', { canIssue: false }), APP('C', { enabled: false })];
    expect(create('grant', (c) => (c.apps = apps)).appOptions.map((a) => a.appCode)).toEqual(['A']);
    expect(create('topup', (c) => (c.apps = apps)).appOptions.map((a) => a.appCode)).toEqual(['A']);
    expect(create('adjust', (c) => (c.apps = apps)).appOptions.map((a) => a.appCode)).toEqual(['A', 'B']);
  });

  it('preselects the only app and the only adjustable account, and prefills the credit limit', () => {
    const adjust = create('adjust', (c) => {
      c.apps = [APP('A')];
      c.accounts = [ACCT('acc-1')];
    });
    expect(adjust.form.controls.appCode.value).toBe('A');
    expect(adjust.form.controls.accountId.value).toBe('acc-1');
    expect(adjust.selectedAccount?.accountId).toBe('acc-1');
    const limit = create('creditLimit', (c) => (c.currentCreditLimit = { code: 'INR', value: 500 }));
    expect(limit.form.controls.creditLimit.value).toBe('500.00');
    const legacy = create('creditLimit', (c) => (c.currentCreditLimit = '75.5'));
    expect(legacy.form.controls.creditLimit.value).toBe('75.50');
    expect(limit.form.controls.amount.disabled).toBe(true);
    expect(limit.form.controls.appCode.disabled).toBe(true);
    expect(adjust.texts).toBeDefined();
  });

  it('enables exactly the controls an action uses', () => {
    const grant = create('grant');
    expect(grant.form.controls.accountId.disabled).toBe(true);
    expect(grant.form.controls.creditLimit.disabled).toBe(true);
    expect(grant.form.controls.amount.enabled).toBe(true);
  });

  it('upper-cases the app code, shows the normalised amount and steps back and cancels', () => {
    const c = create('grant');
    c.form.controls.appCode.setValue('abc');
    c.upperApp();
    expect(c.form.controls.appCode.value).toBe('ABC');
    c.upperApp();
    c.form.controls.amount.setValue('3');
    expect(c.normalizedAmount).toBe('3.00');
    c.form.controls.amount.setValue('');
    expect(c.normalizedAmount).toBe('');
    const cancelled = vi.fn();
    c.cancelled.subscribe(cancelled);
    c.cancel();
    expect(cancelled).toHaveBeenCalledTimes(1);
    c.confirming = true;
    c.saving = true;
    c.back();
    c.cancel();
    expect(c.confirming).toBe(true);
    expect(cancelled).toHaveBeenCalledTimes(1);
    c.saving = false;
    c.back();
    expect(c.confirming).toBe(false);
  });

  it('shows the credit limit as the amount for that action', () => {
    const c = create('creditLimit');
    c.form.controls.creditLimit.setValue('7');
    expect(c.normalizedAmount).toBe('7.00');
  });

  it('does not review an invalid form or submit while saving', () => {
    const c = create('grant');
    c.review();
    expect(c.confirming).toBe(false);
    c.form.patchValue({ amount: '5', appCode: 'A', reason: 'r' });
    c.saving = true;
    c.review();
    c.submit();
    expect(service['grant']).not.toHaveBeenCalled();
  });

  it('tops up a float with its own call', () => {
    const c = create('topup');
    c.form.patchValue({ amount: '5', appCode: 'APP', reason: 'r' });
    c.submit();
    expect(service['floatTopup']).toHaveBeenCalledWith('u1', { amount: { code: 'INR', value: 5 }, appCode: 'APP', reason: 'r' }, expect.any(String));
  });

  it('adjusts an account in the chosen direction', () => {
    const c = create('adjust', (f) => (f.accounts = [ACCT('acc-1')]));
    c.form.patchValue({ direction: 'DEBIT', amount: '2', appCode: 'AA', reason: 'fix' });
    c.submit();
    expect(service['adjust']).toHaveBeenCalledWith({ accountId: 'acc-1', direction: 'DEBIT', amount: { code: 'INR', value: 2 }, appCode: 'AA', reason: 'fix' }, expect.any(String));
  });

  describe('when the amount needs a second person', () => {
    beforeEach(() => errors.codeOf.mockReturnValue('APPROVAL_REQUIRED'));

    it.each([
      ['grant', 'requestGrantApproval', { userId: 'u1', amount: { code: 'INR', value: 9 }, appCode: 'AA', reason: 'r' }, 'grant'],
      ['topup', 'requestFloatApproval', { amount: { code: 'INR', value: 9 }, appCode: 'AA', reason: 'r' }, 'floatTopup'],
      ['adjust', 'requestAdjustmentApproval', { accountId: 'acc-1', direction: 'CREDIT', amount: { code: 'INR', value: 9 }, appCode: 'AA', reason: 'r' }, 'adjust'],
    ] as const)('sends a %s for approval', (action, method, body, direct) => {
      service[direct].mockReturnValue(throwError(() => new Error('approval')));
      const c = create(action, (f) => (f.accounts = [ACCT('acc-1')]));
      const completed = vi.fn();
      c.completed.subscribe(completed);
      c.form.patchValue({ amount: '9', appCode: 'AA', reason: 'r' });
      c.submit();
      const args = service[method].mock.calls[0];
      expect(args[args.length - 1]).toEqual(body);
      expect(notifier.success).toHaveBeenCalledWith('adminWallet.approvals.sent');
      expect(completed).toHaveBeenCalled();
      expect(c.saving).toBe(false);
    });

    it('reports a failed approval request', () => {
      service['grant'].mockReturnValue(throwError(() => new Error('approval')));
      service['requestGrantApproval'].mockReturnValue(throwError(() => new Error('down')));
      const c = create('grant');
      c.form.patchValue({ amount: '9', appCode: 'AA', reason: 'r' });
      c.submit();
      expect(errors.notify).toHaveBeenCalled();
      expect(c.saving).toBe(false);
    });

    it('does not turn a credit limit into an approval', () => {
      service['setCreditLimit'].mockReturnValue(throwError(() => new Error('approval')));
      const c = create('creditLimit');
      c.form.controls.creditLimit.setValue('5');
      c.form.controls.reason.setValue('r');
      c.submit();
      expect(errors.notify).toHaveBeenCalled();
      expect(service['requestGrantApproval']).not.toHaveBeenCalled();
    });
  });
});
