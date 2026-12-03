import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouAmount, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { WalletErrorService } from '../../admin/shared/wallet-error.service';
import { CashHandoverSummary } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletCash } from './agent-wallet-cash';

const SUMMARY: CashHandoverSummary = {
  cashInHand: { code: 'INR', value: 800 },
  pending: { code: 'INR', value: 500 },
  available: { code: 'INR', value: 300 },
  items: [{ id: 'h1', collectorUserId: 'me', amount: { code: 'INR', value: 500 }, note: null, status: 'PENDING', requestedAt: '', decidedBy: null, decidedAt: null, decisionNote: null, appCode: null, journalId: null }],
};

describe('AgentWalletCash', () => {
  let canRequest: boolean;
  let service: { cashHandovers: ReturnType<typeof vi.fn>; requestHandover: ReturnType<typeof vi.fn>; cancelHandover: ReturnType<typeof vi.fn> };
  let errors: { messageFor: ReturnType<typeof vi.fn>; notify: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    canRequest = true;
    service = { cashHandovers: vi.fn(() => of(SUMMARY)), requestHandover: vi.fn(() => of({})), cancelHandover: vi.fn(() => of({})) };
    errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn() };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AgentWalletService, useValue: service },
        { provide: WalletErrorService, useValue: errors },
        { provide: RouNotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: { can: () => canRequest } },
      ],
    });
  });

  function create(): AgentWalletCash {
    const c = TestBed.runInInjectionContext(() => new AgentWalletCash());
    c.ngOnInit();
    return c;
  }

  it('shows what is held, what is waiting and what can still be asked for, and proposes that amount', () => {
    const c = create();

    expect(c.summary?.available).toEqual({ code: 'INR', value: 300 });
    expect(c.amount).toBe('300.00');
    expect(c.hasAvailable).toBe(true);
    c.ngOnDestroy();
  });

  it('has nothing to offer when nothing is available, and still reads a legacy decimal-string amount', () => {
    service.cashHandovers.mockReturnValue(of({ ...SUMMARY, available: { code: 'INR', value: 0 } }));
    const empty = create();
    expect(empty.hasAvailable).toBe(false);
    expect(empty.amount).toBe('');
    empty.ngOnDestroy();

    service.cashHandovers.mockReturnValue(of({ ...SUMMARY, available: '42.5' as unknown as RouAmount }));
    const legacy = create();
    expect(legacy.hasAvailable).toBe(true);
    expect(legacy.amount).toBe('42.50');
    legacy.amount = '42.51';
    expect(legacy.canSubmit).toBe(false);
    legacy.ngOnDestroy();
  });

  it('never lets me ask for more than is available', () => {
    const c = create();

    c.amount = '300.01';
    expect(c.canSubmit).toBe(false);
    c.amount = '300';
    expect(c.canSubmit).toBe(true);
    c.amount = '0';
    expect(c.canSubmit).toBe(false);
    c.ngOnDestroy();
  });

  it('sends the request with a key and refreshes', () => {
    const c = create();
    c.amount = '100';
    c.note = ' at HQ ';

    c.submit();

    expect(service.requestHandover).toHaveBeenCalledTimes(1);
    expect(service.requestHandover.mock.calls[0][0]).toEqual({ amount: { code: 'INR', value: 100 }, note: 'at HQ' });
    expect(typeof service.requestHandover.mock.calls[0][1]).toBe('string');
    expect(notifier.success).toHaveBeenCalledTimes(1);
    expect(service.cashHandovers).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('reports a failed request and keeps what was typed', () => {
    service.requestHandover.mockReturnValue(throwError(() => new Error('400')));
    const c = create();
    c.amount = '100';

    c.submit();

    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(c.amount).toBe('100');
    expect(c.sending).toBe(false);
    c.ngOnDestroy();
  });

  it('withdraws only a request that is still waiting', () => {
    const c = create();

    c.cancel(SUMMARY.items[0]);
    c.cancel({ ...SUMMARY.items[0], status: 'CONFIRMED' });

    expect(service.cancelHandover).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('cannot submit without the privilege', () => {
    canRequest = false;
    const c = create();
    c.amount = '10';

    expect(c.canSubmit).toBe(false);
    c.ngOnDestroy();
  });
});
