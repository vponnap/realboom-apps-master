import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { Subject, of, throwError } from 'rxjs';
import { AGENT_WALLET_PRIVILEGES, AGENT_WALLET_ROUTES, LOAD_PREFILL_PARAMS } from '../agent-wallet.constants';
import { AgentCustomer, WalletPage } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { WalletAmountPipe } from '../wallet-amount.pipe';
import { WalletCurrencyPipe, WalletMoneyPipe } from '../../shared/ui/money.pipes';
import { AgentWalletCustomers } from './agent-wallet-customers';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';

const CUSTOMER: AgentCustomer = {
  customerUserId: 'c-1',
  linkId: 'l-1',
  appCode: 'MATRIMONY',
  source: 'AGENT_LOAD',
  linkedAt: '2026-01-01T00:00:00Z',
  totalLoadedByAgent: { code: 'INR', value: 10000.1 },
  totalConsumed: { code: 'INR', value: 0.3 },
  commissionGenerated: { code: 'INR', value: 0 },
  currentBalance: { code: 'INR', value: 9999.8 },
};

const PAGE: WalletPage<AgentCustomer> = { content: [CUSTOMER], page: 0, size: 20, totalElements: 1, totalPages: 1 };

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

describe('AgentWalletCustomers', () => {
  let fixture: ComponentFixture<AgentWalletCustomers>;
  let component: AgentWalletCustomers;
  let wallet: { customers: Mock };

  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const loadCreditsButtons = (): NodeListOf<HTMLButtonElement> => page().querySelectorAll('button.row-action-btn');

  async function setup(granted: readonly string[]): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletCustomers, WalletAmountPipe, WalletMoneyPipe, WalletCurrencyPipe, ScreenHelp],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouPrivilegeAccessService, useValue: privilegeAccess(granted) },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AgentWalletCustomers);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    wallet = { customers: vi.fn(() => of(PAGE)) };
  });

  it(`hides the "Load credits" row action without ${AGENT_WALLET_PRIVILEGES.load}`, async () => {
    await setup([AGENT_WALLET_PRIVILEGES.customers]);

    expect(page().textContent).toContain('c-1');
    expect(loadCreditsButtons().length).toBe(0);
  });

  it(`shows the "Load credits" row action with ${AGENT_WALLET_PRIVILEGES.load}`, async () => {
    await setup([AGENT_WALLET_PRIVILEGES.customers, 'WALLET_AGENT_LOAD_CREATE']);

    expect(loadCreditsButtons().length).toBe(1);
  });

  it('opens the load screen with the customer and app prefilled', async () => {
    await setup([AGENT_WALLET_PRIVILEGES.load]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    loadCreditsButtons()[0].click();

    expect(navigate).toHaveBeenCalledWith([AGENT_WALLET_ROUTES.load], {
      queryParams: { [LOAD_PREFILL_PARAMS.customer]: 'c-1', [LOAD_PREFILL_PARAMS.app]: 'MATRIMONY' },
    });
  });

  it('loads the first page and renders amounts exactly', async () => {
    await setup([]);

    expect(wallet.customers).toHaveBeenCalledWith(0, component.pageSize);
    expect(component.totalElements).toBe(1);
    expect(page().textContent).toContain('10,000.10');
    expect(page().textContent).toContain('9,999.80');
  });

  it('asks for the new page and resets to page 0 on a page-size change', async () => {
    await setup([]);

    component.goToPage(2);
    expect(wallet.customers).toHaveBeenLastCalledWith(2, component.pageSize);

    component.onPageSizeChange(50);
    expect(wallet.customers).toHaveBeenLastCalledWith(0, 50);
  });

  it('shows the mapped error key when the list fails', async () => {
    wallet.customers.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })));
    await setup([]);

    expect(component.rows).toEqual([]);
    expect(component.errorKey).toBe('agentWallet.errors.DOWNSTREAM_UNAVAILABLE');
    expect(component.isLoading).toBe(false);
  });
});
