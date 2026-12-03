import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { EntryView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletTransactions } from './agent-wallet-transactions';

const ENTRY = {
  postedAt: '2026-03-01T10:00:00Z', journalType: 'GRANT', direction: 'CREDIT', amount: { code: 'INR', value: 12.5 }, appCode: 'MATRIMONY',
  balanceAfter: { code: 'INR', value: 112.5 }, referenceType: 'ORDER', referenceId: 'o1',
} as unknown as EntryView;

describe('AgentWalletTransactions', () => {
  let wallet: { onboardedAppCodes: ReturnType<typeof vi.fn>; transactions: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    wallet = {
      onboardedAppCodes: vi.fn(() => of(['MATRIMONY'])),
      transactions: vi.fn(() => of({ content: [ENTRY], page: 0, size: 20, totalElements: 41, totalPages: 3 })),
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

  function create(): AgentWalletTransactions {
    const c = TestBed.runInInjectionContext(() => new AgentWalletTransactions());
    c.ngOnInit();
    return c;
  }

  it('starts on the float ledger and loads the first page', () => {
    const c = create();
    expect(c.apps).toEqual(['MATRIMONY']);
    expect(wallet.transactions).toHaveBeenCalledWith(expect.objectContaining({ account: 'FLOAT' }), 0, c.pageSize);
    expect(c.rows).toEqual([ENTRY]);
    expect(c.totalElements).toBe(41);
    expect(c.totalPages).toBe(3);
    expect(c.isLoading).toBe(false);
    c.ngOnDestroy();
  });

  it('builds seven columns whose renderers format the entry', () => {
    const c = create();
    expect(c.columns.map((col) => col.key)).toEqual(['postedAt', 'journalType', 'direction', 'amount', 'appCode', 'balanceAfter', 'reference']);
    const render = (key: string) => c.columns.find((col) => col.key === key)?.render?.(ENTRY);
    expect(render('amount')).toContain('12.50');
    expect(render('balanceAfter')).toContain('112.50');
    expect(render('reference')).toBe('ORDER · o1');
    expect(render('postedAt')).toContain('2026');
    expect(render('journalType')).toBeTruthy();
    expect(render('direction')).toBeTruthy();
    // An unknown code is shown as is; a blank one as the empty marker.
    const type = c.columns.find((col) => col.key === 'journalType')?.render;
    expect(type?.({ ...ENTRY, journalType: 'SOMETHING_NEW' as never })).toBe('SOMETHING_NEW');
    expect(type?.({ ...ENTRY, journalType: '' as never })).toBeTruthy();
    c.ngOnDestroy();
  });

  it('rebuilds the columns when the language changes', () => {
    const c = create();
    const before = c.columns;
    TestBed.inject(TranslateService).use('hi');
    expect(c.columns).not.toBe(before);
    c.ngOnDestroy();
  });

  it('switches the ledger account only when it differs, back to page one', () => {
    const c = create();
    c.page = 2;
    wallet.transactions.mockClear();
    c.selectAccount('FLOAT');
    expect(wallet.transactions).not.toHaveBeenCalled();
    c.selectAccount('EARNINGS');
    expect(c.filters.account).toBe('EARNINGS');
    expect(c.page).toBe(0);
    expect(wallet.transactions).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('clears the filters but keeps the account', () => {
    const c = create();
    c.selectAccount('EARNINGS');
    c.filters = { ...c.filters, app: 'X', direction: 'DEBIT', from: '2026-01-01' };
    c.clearFilters();
    expect(c.filters).toEqual({ account: 'EARNINGS', app: '', direction: '', from: '', to: '' });
    c.ngOnDestroy();
  });

  it('pages and changes the page size', () => {
    const c = create();
    c.goToPage(2);
    expect(wallet.transactions).toHaveBeenLastCalledWith(expect.anything(), 2, c.pageSize);
    c.page = 2;
    c.onPageSizeChange(50);
    expect(c.page).toBe(0);
    expect(wallet.transactions).toHaveBeenLastCalledWith(expect.anything(), 0, 50);
    c.ngOnDestroy();
  });

  it('falls back to the row count when the server sends no totals', () => {
    wallet.transactions.mockReturnValue(of({ content: undefined }));
    const c = create();
    expect(c.rows).toEqual([]);
    expect(c.totalElements).toBe(0);
    expect(c.totalPages).toBe(0);
    c.ngOnDestroy();
  });

  it('shows an error key and no rows when loading fails', () => {
    wallet.transactions.mockReturnValue(throwError(() => ({ status: 500 })));
    const c = create();
    expect(c.rows).toEqual([]);
    expect(c.errorKey).toBeTruthy();
    expect(c.isLoading).toBe(false);
    c.ngOnDestroy();
  });

  it('drops the response of a superseded request', () => {
    const first = new Subject<unknown>();
    wallet.transactions.mockReturnValueOnce(first);
    const c = create();
    wallet.transactions.mockReturnValue(of({ content: [ENTRY], totalElements: 1, totalPages: 1 }));
    c.load();
    first.next({ content: [], totalElements: 99, totalPages: 9 });
    expect(c.totalElements).toBe(1);
    c.ngOnDestroy();
  });
});
