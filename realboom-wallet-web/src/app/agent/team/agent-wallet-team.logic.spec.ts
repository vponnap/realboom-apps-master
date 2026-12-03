import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletTeam } from './agent-wallet-team';

const TEAM = [{ userId: 'm1', displayName: 'Mina' }, { userId: 'm2', displayName: null }];

describe('AgentWalletTeam logic', () => {
  let wallet: Record<string, ReturnType<typeof vi.fn>>;
  let dialogs: { confirm: ReturnType<typeof vi.fn> };
  let notify: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    wallet = {
      onboardedAppCodes: vi.fn(() => of(['A', 'B'])),
      team: vi.fn(() => of(TEAM)),
      myWallet: vi.fn(() => of({ balance: { code: 'INR', value: 100 } })),
      distribute: vi.fn(() => of({ journalId: 'j' })),
      newIdempotencyKey: vi.fn(() => 'k1'),
    };
    dialogs = { confirm: vi.fn(() => of(true)) };
    notify = { success: vi.fn(), error: vi.fn() };
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(): AgentWalletTeam {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouAppDialogService, useValue: dialogs },
        { provide: RouNotificationService, useValue: notify },
        { provide: RouPrivilegeAccessService, useValue: { can: () => true } },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new AgentWalletTeam());
    c.ngOnInit();
    return c;
  }

  it('shows an error state when the team cannot be loaded', () => {
    wallet['team'].mockReturnValue(throwError(() => ({ status: 500 })));
    const c = create();
    expect(c.state).toBe('error');
    expect(c.errorKey).toBeTruthy();
    c.ngOnDestroy();
  });

  it('leaves the app unchosen when the manager holds several, and forgets the balance if it cannot be read', () => {
    wallet['myWallet'].mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.form.controls.appCode.value).toBe('');
    expect(c.balance).toBeNull();
    expect(c.exceedsBalance).toBe(false);
    c.ngOnDestroy();
  });

  it('labels a member by name or id, toggles and includes a member as soon as an amount is typed', () => {
    const c = create();
    expect(c.label(TEAM[0] as never)).toBe('Mina');
    expect(c.label(TEAM[1] as never)).toBe('m2');
    c.toggle(c.rows[0]);
    expect(c.rows[0].included).toBe(true);
    c.toggle(c.rows[0]);
    c.setAmount(c.rows[1], '5');
    expect(c.rows[1].included).toBe(true);
    c.setAmount(c.rows[0], '  ');
    expect(c.rows[0].included).toBe(false);
    c.ngOnDestroy();
  });

  it('does not split without a total or without anyone selected, and clears all amounts', () => {
    const c = create();
    c.splitEqually();
    expect(c.canSplit).toBe(false);
    c.rows[0].included = true;
    c.form.controls.total.setValue('10');
    expect(c.canSplit).toBe(true);
    c.form.controls.total.setValue('');
    c.splitEqually();
    expect(c.rows[0].amount).toBe('');
    c.rows[0].amount = '3';
    c.rows[1].amount = '4';
    c.clearAmounts();
    expect(c.rows.map((r) => r.amount)).toEqual(['', '']);
    c.ngOnDestroy();
  });

  it('shares to the chosen people, resets the form, and refreshes the balance', () => {
    const c = create();
    c.form.patchValue({ appCode: 'A', note: ' thanks ' });
    c.setAmount(c.rows[0], '2');
    c.setAmount(c.rows[1], '3.5');
    c.submit();
    expect(wallet['distribute']).toHaveBeenCalledWith(
      { appCode: 'A', note: 'thanks', items: [{ recipientUserId: 'm1', amount: { code: 'INR', value: 2 } }, { recipientUserId: 'm2', amount: { code: 'INR', value: 3.5 } }] }, 'k1',
    );
    expect(c.rows.every((r) => !r.included && r.amount === '')).toBe(true);
    expect(wallet['myWallet']).toHaveBeenCalledTimes(2);
    expect(c.lastJournal).toEqual({ journalId: 'j' });
    c.ngOnDestroy();
  });

  it('reports a failed share and keeps the amounts', () => {
    wallet['distribute'].mockReturnValue(throwError(() => ({ status: 500 })));
    const c = create();
    c.form.patchValue({ appCode: 'A' });
    c.setAmount(c.rows[0], '2');
    c.submit();
    expect(c.errorKey).toBeTruthy();
    expect(notify.error).toHaveBeenCalled();
    expect(c.rows[0].included).toBe(true);
    expect(c.submitting).toBe(false);
    c.ngOnDestroy();
  });

  it('does not submit while another submission is running', () => {
    const c = create();
    c.form.patchValue({ appCode: 'A' });
    c.setAmount(c.rows[0], '2');
    c.submitting = true;
    c.submit();
    expect(dialogs.confirm).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });
});
