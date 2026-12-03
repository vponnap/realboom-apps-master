import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { Payments } from './payments';
import { PAYMENTS_PRIVILEGES } from './payments.constants';
import { OpsPaymentTransaction } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';

describe('Payments privileges', () => {
  let granted: Set<string>;
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  const payment = { id: 'p1', status: 'SUCCEEDED' } as OpsPaymentTransaction;

  function create(): Payments {
    TestBed.configureTestingModule({
      declarations: [Payments],
      imports: [TranslateModule.forRoot(), FormsModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        {
          provide: RouPrivilegeAccessService,
          useValue: {
            can: (codes: string | string[]) => [codes].flat().some((code) => granted.has(code)),
            changes$: of(),
          },
        },
      ],
    });
    return TestBed.createComponent(Payments).componentInstance;
  }

  beforeEach(() => {
    granted = new Set();
    api = { get: vi.fn().mockReturnValue(of({ content: [] })), post: vi.fn().mockReturnValue(of(payment)) };
    confirm = vi.fn().mockReturnValue(of('reason'));
  });

  it('blocks recheck, override and refund without their privileges', () => {
    const page = create();
    page.recheck(payment);
    page.override(payment, 'FAILED');
    page.refund(payment, 'GATEWAY');
    expect(api.post).not.toHaveBeenCalled();
    expect(confirm).not.toHaveBeenCalled();
  });

  it('allows recheck only with MATRIMONY_PAYMENT_RECHECK', () => {
    granted.add(PAYMENTS_PRIVILEGES.recheck);
    const page = create();
    page.override(payment, 'FAILED');
    expect(api.post).not.toHaveBeenCalled();
    page.recheck(payment);
    expect(api.post).toHaveBeenCalledWith('/ops/payments/p1/recheck');
  });

  it('allows a refund only with MATRIMONY_PAYMENT_REFUND', () => {
    granted.add(PAYMENTS_PRIVILEGES.refund);
    const page = create();
    page.refund(payment, 'MANUAL');
    expect(api.post).toHaveBeenCalledWith('/ops/payments/p1/refund', { mode: 'MANUAL', reason: 'reason' });
  });
});
