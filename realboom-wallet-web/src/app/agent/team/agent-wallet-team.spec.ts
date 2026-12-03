import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService, RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { Subject, of, throwError } from 'rxjs';
import { AGENT_WALLET_PRIVILEGES } from '../agent-wallet.constants';
import { JournalView, TeamMember } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { WalletAmountPipe } from '../wallet-amount.pipe';
import { WalletCurrencyPipe, WalletMoneyPipe } from '../../shared/ui/money.pipes';
import { AgentWalletTeam } from './agent-wallet-team';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';
import { EmptyState } from '../../shared/ui/view-states/empty-state';
import { LoadingState } from '../../shared/ui/view-states/loading-state';

const TEAM: TeamMember[] = [
  { userId: 'asha', displayName: 'Asha' },
  { userId: 'bala', displayName: 'Bala' },
  { userId: 'chitra', displayName: null },
];

const JOURNAL = { journalId: 'j-1', totalAmount: { code: 'INR', value: 300 }, appCode: 'MATRIMONY' } as JournalView;

function privilegeAccess(granted: readonly string[]) {
  return {
    changes$: new Subject<void>(),
    can: (codes: string | readonly string[] | null | undefined): boolean => {
      const wanted = typeof codes === 'string' ? [codes] : [...(codes ?? [])];
      return wanted.length === 0 || wanted.some((code) => granted.includes(code));
    },
  };
}

describe('AgentWalletTeam', () => {
  let fixture: ComponentFixture<AgentWalletTeam>;
  let component: AgentWalletTeam;
  let keyCounter: number;
  let wallet: { team: Mock; myWallet: Mock; distribute: Mock; onboardedAppCodes: Mock; newIdempotencyKey: Mock };
  let dialogs: { confirm: Mock };
  let notify: { success: Mock; error: Mock };

  async function setup(granted: readonly string[]): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        ReactiveFormsModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletTeam, WalletAmountPipe, WalletMoneyPipe, WalletCurrencyPipe, ScreenHelp, EmptyState, LoadingState],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouPrivilegeAccessService, useValue: privilegeAccess(granted) },
        { provide: RouAppDialogService, useValue: dialogs },
        { provide: RouNotificationService, useValue: notify },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AgentWalletTeam);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    keyCounter = 0;
    wallet = {
      team: vi.fn(() => of(TEAM)),
      myWallet: vi.fn(() => of({ balance: { code: 'INR', value: 1000 } })),
      distribute: vi.fn(() => of(JOURNAL)),
      onboardedAppCodes: vi.fn(() => of(['MATRIMONY'])),
      newIdempotencyKey: vi.fn(() => `key-${++keyCounter}`),
    };
    dialogs = { confirm: vi.fn(() => of(true)) };
    notify = { success: vi.fn(), error: vi.fn() };
  });

  it('lists the team and preselects the only app', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute, AGENT_WALLET_PRIVILEGES.selfRead]);

    expect(component.rows.map((row) => row.member.userId)).toEqual(['asha', 'bala', 'chitra']);
    expect(component.form.controls.appCode.value).toBe('MATRIMONY');
    expect(component.balance).toEqual({ code: 'INR', value: 1000 });
    expect(component.label(TEAM[2])).toBe('chitra');
  });

  it('does not read the own balance without the privilege to', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    expect(wallet.myWallet).not.toHaveBeenCalled();
    expect(component.balance).toBeNull();
  });

  it('splits a total equally among the selected people, exactly', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    component.toggle(component.rows[0]);
    component.toggle(component.rows[1]);
    component.toggle(component.rows[2]);
    component.form.controls.total.setValue('100');

    component.splitEqually();

    expect(component.rows.map((row) => row.amount)).toEqual(['33.34', '33.33', '33.33']);
    expect(component.totalShared).toBe('100.00');
  });

  it('shares different amounts: only people with an amount are paid, in one request', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    component.setAmount(component.rows[0], '250');
    component.setAmount(component.rows[1], '50.5');
    component.form.controls.note.setValue('  October budget ');
    expect(component.canSubmit).toBe(true);

    component.submit();

    expect(dialogs.confirm).toHaveBeenCalledTimes(1);
    expect(wallet.distribute).toHaveBeenCalledWith(
      {
        appCode: 'MATRIMONY',
        note: 'October budget',
        items: [
          { recipientUserId: 'asha', amount: { code: 'INR', value: 250 } },
          { recipientUserId: 'bala', amount: { code: 'INR', value: 50.5 } },
        ],
      },
      'key-1',
    );
    expect(notify.success).toHaveBeenCalled();
    expect(component.rows.every((row) => !row.included && row.amount === '')).toBe(true);
  });

  it('refuses a selected person with no valid amount', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    component.setAmount(component.rows[0], '250');
    component.toggle(component.rows[1]);

    expect(component.rowInvalid(component.rows[1])).toBe(true);
    expect(component.canSubmit).toBe(false);
    component.submit();
    expect(wallet.distribute).not.toHaveBeenCalled();
  });

  it('warns when the total is more than the wallet balance, compared exactly', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute, AGENT_WALLET_PRIVILEGES.selfRead]);
    component.setAmount(component.rows[0], '1000.00');
    expect(component.exceedsBalance).toBe(false);
    component.setAmount(component.rows[1], '0.01');
    expect(component.exceedsBalance).toBe(true);
  });

  it('does not share when the confirmation is cancelled', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    dialogs.confirm.mockReturnValueOnce(of(false));
    component.setAmount(component.rows[0], '10');

    component.submit();

    expect(wallet.distribute).not.toHaveBeenCalled();
  });

  it('reuses the idempotency key when the same request is retried, and a new one when it changes', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    wallet.distribute.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 }))).mockReturnValue(of(JOURNAL));
    component.setAmount(component.rows[0], '10');
    const request = { appCode: 'MATRIMONY', items: [{ recipientUserId: 'asha', amount: { code: 'INR', value: 10 } }] };

    component.send(request);
    component.send({ ...request });
    component.send({ ...request, items: [{ recipientUserId: 'asha', amount: { code: 'INR', value: 11 } }] });

    expect(wallet.distribute.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-1', 'key-2']);
  });

  it('shows an empty state when nobody reports to the user', async () => {
    wallet.team.mockReturnValue(of([]));
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    expect(component.rows).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('agentWallet.team.empty');
  });

  it('shows the share button with the distribute privilege', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamDistribute]);
    expect((fixture.nativeElement as HTMLElement).querySelector('button.team-submit')).not.toBeNull();
  });

  it('hides the share button without the distribute privilege', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.teamList]);
    expect((fixture.nativeElement as HTMLElement).querySelector('button.team-submit')).toBeNull();
  });
});
