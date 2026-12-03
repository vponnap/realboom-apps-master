import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { WalletAdminService } from '../wallet-admin.service';
import { WalletErrorService } from '../wallet-error.service';
import { WalletValueAction } from './value-form.constants';
import { WalletValueForm } from './value-form';
import { RouNotificationService } from 'rou-shared-lib';

describe('WalletValueForm', () => {
  let service: {
    grant: ReturnType<typeof vi.fn>;
    floatTopup: ReturnType<typeof vi.fn>;
    adjust: ReturnType<typeof vi.fn>;
    setCreditLimit: ReturnType<typeof vi.fn>;
  };
  let errors: { notify: ReturnType<typeof vi.fn>; codeOf: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    service = { grant: vi.fn(() => of({})), floatTopup: vi.fn(() => of({})), adjust: vi.fn(() => of({})), setCreditLimit: vi.fn(() => of({})) };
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

  function create(action: WalletValueAction): WalletValueForm {
    const c = TestBed.runInInjectionContext(() => new WalletValueForm());
    c.action = action;
    c.userId = 'u1';
    c.ngOnChanges();
    return c;
  }

  it('grants with a normalised amount and an Idempotency-Key', () => {
    const c = create('grant');
    const completed = vi.fn();
    c.completed.subscribe(completed);
    c.form.patchValue({ amount: '12.5', appCode: 'MATRIMONY', reason: ' promo ' });

    c.review();
    expect(c.confirming).toBe(true);
    c.submit();

    expect(service.grant).toHaveBeenCalledTimes(1);
    const [body, key] = service.grant.mock.calls[0];
    expect(body).toEqual({ userId: 'u1', amount: { code: 'INR', value: 12.5 }, appCode: 'MATRIMONY', reason: 'promo' });
    expect(typeof key).toBe('string');
    expect(completed).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('reuses the Idempotency-Key when the same submission is retried, and starts a new one after success', () => {
    service.grant.mockReturnValueOnce(throwError(() => new Error('timeout')));
    const c = create('grant');
    c.form.patchValue({ amount: '10', appCode: 'MATRIMONY', reason: 'promo' });
    c.review();

    c.submit();
    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(c.confirming).toBe(true);
    c.submit();

    const firstKey = service.grant.mock.calls[0][1];
    expect(service.grant.mock.calls[1][1]).toBe(firstKey);

    c.review();
    c.submit();
    expect(service.grant.mock.calls[2][1]).not.toBe(firstKey);
    c.ngOnDestroy();
  });

  it('uses a new key when the values change between attempts', () => {
    service.grant.mockReturnValueOnce(throwError(() => new Error('timeout')));
    const c = create('grant');
    c.form.patchValue({ amount: '10', appCode: 'MATRIMONY', reason: 'promo' });
    c.review();
    c.submit();

    c.back();
    c.form.patchValue({ amount: '20' });
    c.review();
    c.submit();

    expect(service.grant.mock.calls[1][1]).not.toBe(service.grant.mock.calls[0][1]);
    c.ngOnDestroy();
  });

  it('rejects a blank reason and a malformed amount', () => {
    const c = create('topup');
    c.form.patchValue({ amount: '1.234', appCode: 'BESTRIDE', reason: '   ' });

    c.review();

    expect(c.confirming).toBe(false);
    expect(c.form.controls.amount.hasError('amount')).toBe(true);
    expect(c.form.controls.reason.invalid).toBe(true);
    expect(service.floatTopup).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('sets the credit limit without an Idempotency-Key', () => {
    const c = create('creditLimit');
    c.form.patchValue({ creditLimit: '500', reason: 'trusted' });
    c.review();
    c.submit();

    expect(service.setCreditLimit).toHaveBeenCalledWith('u1', { creditLimit: { code: 'INR', value: 500 }, reason: 'trusted' });
    expect(service.setCreditLimit.mock.calls[0]).toHaveLength(2);
    c.ngOnDestroy();
  });
});
