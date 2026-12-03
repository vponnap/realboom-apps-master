import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { WalletErrorService } from '../../admin/shared/wallet-error.service';
import { AGENT_WALLET_PRIVILEGES } from '../agent-wallet.constants';
import { CashHandover } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletCash } from './agent-wallet-cash';

const SUMMARY = { available: { code: 'INR', value: 80 }, cashInHand: { code: 'INR', value: 100 }, requests: [] };
const PENDING = { id: 'h1', status: 'PENDING' } as CashHandover;

describe('AgentWalletCash logic', () => {
  let service: Record<string, ReturnType<typeof vi.fn>>;
  let errors: { messageFor: ReturnType<typeof vi.fn>; notify: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };
  let granted: Set<string>;

  beforeEach(() => {
    granted = new Set([AGENT_WALLET_PRIVILEGES.cashHandoverCreate, AGENT_WALLET_PRIVILEGES.cashHandoverCancel]);
    service = {
      cashHandovers: vi.fn(() => of(SUMMARY)),
      requestHandover: vi.fn(() => of({})),
      cancelHandover: vi.fn(() => of({})),
    };
    errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn() };
    notifier = { success: vi.fn() };
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(): AgentWalletCash {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AgentWalletService, useValue: service },
        { provide: WalletErrorService, useValue: errors },
        { provide: RouNotificationService, useValue: notifier },
        { provide: RouPrivilegeAccessService, useValue: { can: (code: string) => granted.has(code) } },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new AgentWalletCash());
    c.ngOnInit();
    return c;
  }

  it('loads the summary and proposes everything that may still be asked for', () => {
    const c = create();
    expect(c.summary).toBe(SUMMARY);
    expect(c.amount).toBe('80.00');
    expect(c.loading).toBe(false);
    expect(c.trackById(0, PENDING)).toBe('h1');
    c.ngOnDestroy();
  });

  it('does not overwrite a typed amount or propose zero', () => {
    const c = create();
    c.amount = '5';
    c.load();
    expect(c.amount).toBe('5');
    c.ngOnDestroy();
    service['cashHandovers'].mockReturnValue(of({ ...SUMMARY, available: { code: 'INR', value: 0 } }));
    const empty = create();
    expect(empty.amount).toBe('');
    empty.ngOnDestroy();
  });

  it('shows a load error', () => {
    service['cashHandovers'].mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('allows asking only for a positive amount within what is available, with the privilege', () => {
    const c = create();
    c.amount = '80.01';
    expect(c.canSubmit).toBe(false);
    c.amount = '0';
    expect(c.canSubmit).toBe(false);
    c.amount = '80';
    expect(c.canSubmit).toBe(true);
    c.ngOnDestroy();
    granted.clear();
    const viewer = create();
    viewer.amount = '5';
    expect(viewer.canSubmit).toBe(false);
    viewer.submit();
    expect(service['requestHandover']).not.toHaveBeenCalled();
    viewer.ngOnDestroy();
  });

  it('requests a handover with a trimmed note, clears the form and reloads', () => {
    const c = create();
    c.amount = '50';
    c.note = ' at counter ';
    c.submit();
    expect(service['requestHandover']).toHaveBeenCalledWith({ amount: { code: 'INR', value: 50 }, note: 'at counter' }, expect.any(String));
    expect(notifier.success).toHaveBeenCalled();
    expect(service['cashHandovers']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('sends no note when it is blank, and reuses the key when a failed request is retried', () => {
    service['requestHandover'].mockReturnValueOnce(throwError(() => new Error('x')));
    const c = create();
    c.amount = '50';
    c.submit();
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'agentWallet.cash.requestFailed');
    expect(c.sending).toBe(false);
    c.submit();
    const [first, second] = service['requestHandover'].mock.calls;
    expect(first[0]).toEqual({ amount: { code: 'INR', value: 50 }, note: undefined });
    expect(first[1]).toBe(second[1]);
    c.ngOnDestroy();
  });

  it('cancels only pending requests, and only with the privilege', () => {
    const c = create();
    c.cancel({ id: 'h2', status: 'CONFIRMED' } as CashHandover);
    expect(service['cancelHandover']).not.toHaveBeenCalled();
    c.cancel(PENDING);
    expect(service['cancelHandover']).toHaveBeenCalledWith('h1');
    expect(notifier.success).toHaveBeenCalled();
    c.ngOnDestroy();
    granted.clear();
    const viewer = create();
    viewer.cancel(PENDING);
    expect(service['cancelHandover']).toHaveBeenCalledTimes(1);
    viewer.ngOnDestroy();
  });

  it('reports a failed cancellation', () => {
    service['cancelHandover'].mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.cancel(PENDING);
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'agentWallet.cash.cancelFailed');
    c.ngOnDestroy();
  });
});
