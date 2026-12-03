import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, RouterModule, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { of, throwError } from 'rxjs';
import { AGENT_WALLET_ROUTES, CUSTOMER_STATEMENT_PAGE_SIZE } from '../../agent-wallet.constants';
import { CustomerStatement } from '../../agent-wallet.models';
import { AgentWalletService } from '../../agent-wallet.service';
import { WalletCurrencyPipe, WalletMoneyPipe } from '../../../shared/ui/money.pipes';
import { AgentWalletCustomerStatement } from './agent-wallet-customer-statement';

const STATEMENT: CustomerStatement = {
  period: { month: '2026-10', timezone: 'Asia/Kolkata' },
  openingBalance: { code: 'INR', value: 100 },
  closingBalance: { code: 'INR', value: 150 },
  totals: { credits: { code: 'INR', value: 100 }, debits: { code: 'INR', value: 50 }, count: 2 },
  reconciled: true,
  lines: [
    {
      entryId: 'e-1',
      postedAt: '2026-10-02T05:00:00Z',
      description: 'Credits loaded by agent',
      journalType: 'AGENT_LOAD',
      category: 'LOAD',
      appCode: 'MATRIMONY',
      credit: { code: 'INR', value: 100 },
      debit: null,
      balanceAfter: { code: 'INR', value: 200 },
    },
    {
      entryId: 'e-2',
      postedAt: '2026-10-03T05:00:00Z',
      description: 'Used',
      journalType: 'CONSUME',
      category: 'SPEND',
      appCode: 'MATRIMONY',
      credit: null,
      debit: { code: 'INR', value: 50 },
      balanceAfter: { code: 'INR', value: 150 },
    },
  ],
  page: 0,
  size: CUSTOMER_STATEMENT_PAGE_SIZE,
  totalLines: 2,
  totalPages: 1,
};

describe('AgentWalletCustomerStatement', () => {
  let fixture: ComponentFixture<AgentWalletCustomerStatement>;
  let component: AgentWalletCustomerStatement;
  let wallet: { customerStatement: Mock; customerStatementMonths: Mock };

  async function setup(): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletCustomerStatement, WalletMoneyPipe, WalletCurrencyPipe],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ customerUserId: 'c-1' }) } } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AgentWalletCustomerStatement);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    wallet = {
      customerStatementMonths: vi.fn(() => of({ months: [{ month: '2026-10', count: 2 }, { month: '2026-09', count: 1 }] })),
      customerStatement: vi.fn(() => of(STATEMENT)),
    };
  });

  it('opens on the newest month with activity and shows its balances, credits and debits', async () => {
    await setup();

    expect(wallet.customerStatementMonths).toHaveBeenCalledWith('c-1');
    expect(wallet.customerStatement).toHaveBeenCalledWith('c-1', '2026-10', 0, CUSTOMER_STATEMENT_PAGE_SIZE);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('100.00');
    expect(text).toContain('150.00');
    expect(component.statement?.lines.length).toBe(2);
  });

  it('loads the chosen month from page 0', async () => {
    await setup();
    component.goToPage(1);

    component.onMonthChange('2026-09');

    expect(component.page).toBe(0);
    expect(wallet.customerStatement).toHaveBeenLastCalledWith('c-1', '2026-09', 0, CUSTOMER_STATEMENT_PAGE_SIZE);
  });

  it('asks for the current month when the customer has no activity yet', async () => {
    wallet.customerStatementMonths.mockReturnValue(of({ months: [] }));
    await setup();

    expect(wallet.customerStatement).toHaveBeenCalledWith('c-1', null, 0, CUSTOMER_STATEMENT_PAGE_SIZE);
  });

  it('shows the mapped error key when the customer is not linked to the agent', async () => {
    wallet.customerStatement.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    await setup();

    expect(component.statement).toBeNull();
    expect(component.errorKey).toBe('agentWallet.errors.DOWNSTREAM_UNAVAILABLE');
    expect(component.isLoading).toBe(false);
  });

  it('goes back to the customers list', async () => {
    await setup();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    component.back();

    expect(navigate).toHaveBeenCalledWith([AGENT_WALLET_ROUTES.customers]);
  });
});
