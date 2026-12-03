import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouAmount, RouTimezoneService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { EntryView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletEarnings } from './agent-wallet-earnings';

const E1 = { postedAt: '2026-03-01T10:00:00Z', journalType: 'COMMISSION', amount: { code: 'INR', value: 1.1 }, appCode: 'M', referenceType: null, referenceId: null, journalId: 'j1' } as unknown as EntryView;
const E2 = { ...E1, amount: { code: 'INR', value: 2.25 } } as EntryView;

describe('AgentWalletEarnings', () => {
  let wallet: { onboardedAppCodes: ReturnType<typeof vi.fn>; earnings: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    wallet = {
      onboardedAppCodes: vi.fn(() => of(['M'])),
      earnings: vi.fn(() => of({ content: [E1, E2], page: 0, size: 20, totalElements: 30, totalPages: 2 })),
    };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouTimezoneService, useValue: { effectiveTimezone: () => 'UTC' } },
      ],
    });
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(): AgentWalletEarnings {
    const c = TestBed.runInInjectionContext(() => new AgentWalletEarnings());
    c.ngOnInit();
    return c;
  }

  it('loads earnings and sums the page exactly', () => {
    const c = create();
    expect(c.apps).toEqual(['M']);
    expect(wallet.earnings).toHaveBeenCalledWith({ app: '', from: '', to: '' }, 0, c.pageSize);
    expect(c.rows).toHaveLength(2);
    expect(c.pageTotal).toBe('3.35');
    expect(c.totalElements).toBe(30);
    expect(c.totalPages).toBe(2);
    c.ngOnDestroy();
  });

  it('still sums and shows a legacy decimal-string amount', () => {
    const legacy = { ...E1, amount: '0.65' as unknown as RouAmount } as EntryView;
    wallet.earnings.mockReturnValue(of({ content: [legacy, E2], page: 0, size: 20, totalElements: 2, totalPages: 1 }));
    const c = create();
    expect(c.pageTotal).toBe('2.90');
    expect(c.columns.find((col) => col.key === 'amount')?.render?.(legacy)).toBe('0.65');
    c.ngOnDestroy();
  });

  it('renders the six columns', () => {
    const c = create();
    expect(c.columns.map((col) => col.key)).toEqual(['postedAt', 'journalType', 'appCode', 'amount', 'counterpartyUserId', 'reference']);
    const render = (key: string, row: EntryView = E1) => c.columns.find((col) => col.key === key)?.render?.(row);
    expect(render('amount')).toContain('1.10');
    expect(render('postedAt')).toContain('2026');
    expect(render('journalType')).toBeTruthy();
    expect(render('journalType', { ...E1, journalType: 'WEIRD' as never })).toBe('WEIRD');
    expect(render('reference')).toBeTruthy();
    c.ngOnDestroy();
  });

  it('rebuilds columns on language change', () => {
    const c = create();
    const before = c.columns;
    TestBed.inject(TranslateService).use('hi');
    expect(c.columns).not.toBe(before);
    c.ngOnDestroy();
  });

  it('applies and clears filters from page one', () => {
    const c = create();
    c.page = 3;
    c.filters = { app: 'M', from: '2026-01-01', to: '2026-02-01' };
    c.applyFilters();
    expect(c.page).toBe(0);
    expect(wallet.earnings).toHaveBeenLastCalledWith({ app: 'M', from: '2026-01-01', to: '2026-02-01' }, 0, c.pageSize);
    c.clearFilters();
    expect(c.filters).toEqual({ app: '', from: '', to: '' });
    c.ngOnDestroy();
  });

  it('pages and resizes', () => {
    const c = create();
    c.goToPage(1);
    expect(wallet.earnings).toHaveBeenLastCalledWith(expect.anything(), 1, c.pageSize);
    c.onPageSizeChange(100);
    expect(c.page).toBe(0);
    expect(c.pageSize).toBe(100);
    c.ngOnDestroy();
  });

  it('defaults totals when the response has none', () => {
    wallet.earnings.mockReturnValue(of({}));
    const c = create();
    expect(c.rows).toEqual([]);
    expect(c.pageTotal).toBe('0.00');
    expect(c.totalElements).toBe(0);
    c.ngOnDestroy();
  });

  it('shows an error and zero total when loading fails', () => {
    wallet.earnings.mockReturnValue(throwError(() => ({ status: 500 })));
    const c = create();
    expect(c.rows).toEqual([]);
    expect(c.pageTotal).toBe('0.00');
    expect(c.errorKey).toBeTruthy();
    expect(c.isLoading).toBe(false);
    c.ngOnDestroy();
  });
});
