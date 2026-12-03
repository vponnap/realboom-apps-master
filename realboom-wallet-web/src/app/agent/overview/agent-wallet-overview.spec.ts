import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { Subject, of, throwError } from 'rxjs';
import { AGENT_WALLET_PRIVILEGES } from '../agent-wallet.constants';
import { AgentSummary } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { WalletAmountPipe } from '../wallet-amount.pipe';
import { WalletCurrencyPipe, WalletMoneyPipe } from '../../shared/ui/money.pipes';
import { AgentWalletOverview } from './agent-wallet-overview';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';

const SUMMARY: AgentSummary = {
  userId: 'agent-1',
  floatAccountId: 'fa-1',
  floatBalance: { code: 'INR', value: 10000.1 },
  creditLimit: { code: 'INR', value: 5000 },
  available: { code: 'INR', value: 15000.1 },
  earningsAccountId: 'ea-1',
  earningsBalance: { code: 'INR', value: 0.3 },
  status: 'ACTIVE',
  floatPerApp: [{ appCode: 'MATRIMONY', totalCredit: { code: 'INR', value: 20000 }, totalDebit: { code: 'INR', value: 9999.9 }, lastEntryAt: '2026-01-02T00:00:00Z' }],
  earningsPerApp: [{ appCode: 'MATRIMONY', totalCredit: { code: 'INR', value: 0.3 }, totalDebit: { code: 'INR', value: 0 }, lastEntryAt: '2026-01-03T00:00:00Z' }],
};

/** Stand-in for RouPrivilegeAccessService (what `*rouHasPrivilege` asks): grants exactly {@code granted}. */
function privilegeAccess(granted: readonly string[]) {
  return {
    changes$: new Subject<void>(),
    can: (codes: string | readonly string[] | null | undefined): boolean => {
      const wanted = typeof codes === 'string' ? [codes] : [...(codes ?? [])];
      return wanted.length === 0 || wanted.some((code) => granted.includes(code));
    },
  };
}

describe('AgentWalletOverview', () => {
  let fixture: ComponentFixture<AgentWalletOverview>;
  let component: AgentWalletOverview;
  let wallet: { summary: Mock };

  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;

  async function setup(granted: readonly string[]): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletOverview, WalletAmountPipe, WalletMoneyPipe, WalletCurrencyPipe, ScreenHelp],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouPrivilegeAccessService, useValue: privilegeAccess(granted) },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AgentWalletOverview);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    wallet = { summary: vi.fn(() => of(SUMMARY)) };
  });

  it('renders the balances from the summary, formatted exactly', async () => {
    await setup([]);

    expect(component.stats.map((s) => s.value)).toEqual(['10,000.10', '5,000.00', '15,000.10', '0.30']);
    const text = page().textContent ?? '';
    expect(text).toContain('10,000.10');
    expect(text).toContain('15,000.10');
    expect(text).toContain('0.30');
    // Per-app table: float debit of the only app.
    expect(text).toContain('9,999.90');
    expect(component.rows.length).toBe(1);
    expect(component.isFrozen).toBe(false);
  });

  it('has no quick-link tiles: the sidebar already lists those screens', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.load]);

    expect(page().querySelectorAll('a.quick-link').length).toBe(0);
  });

  it('flags a frozen account', async () => {
    wallet.summary.mockReturnValueOnce(of({ ...SUMMARY, status: 'FROZEN' }));
    await setup([]);

    expect(component.isFrozen).toBe(true);
    expect(component.statusLabel).toBe('agentWallet.accountStatuses.FROZEN');
  });

  it('shows the mapped error and no stats when the summary fails', async () => {
    wallet.summary.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })));
    await setup([]);

    expect(component.errorKey).toBe('agentWallet.errors.DOWNSTREAM_UNAVAILABLE');
    expect(component.stats.map((s) => s.value)).toEqual(['—', '—', '—', '—']);
    expect(component.isLoading).toBe(false);
  });
});
