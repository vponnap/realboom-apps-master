import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { buttonsLabelled, configureScreen, pageOf, texts } from '../../../testing/franchise-admin.testing';
import { CommissionStatement, LedgerEntry } from '../franchise-admin.models';
import { FranchiseLedgerScreen, ledgerRangeValidator } from './franchise-ledger';
import { FormControl, FormGroup } from '@angular/forms';

const service = { statement: vi.fn(), listLedgerEntries: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const STATEMENT: CommissionStatement = {
  franchiseId: 'f1', fromDay: '2026-10-01', toDay: '2026-10-31',
  lines: [{ party: 'OWNER', amount: { code: 'INR', value: 677.96 }, entries: 2 }],
  summaries: [{ net: { code: 'INR', value: 1694.92 }, gst: { code: 'INR', value: 305.08 }, gross: { code: 'INR', value: 2000 } }],
};
const entry = (over: Partial<LedgerEntry> = {}): LedgerEntry => ({
  id: 'e1', franchiseId: 'f1', eventId: 'ev1', eventType: 'PAYMENT', party: 'OWNER', partyRef: 'u1', amount: { code: 'INR', value: 100 }, planId: 'p1', planVersion: 2,
  postedAt: '2026-10-31T10:00:00Z', reversesEntryId: null, ...over,
});

async function create(privileges = ['LEDGER_ENTRY_LIST', 'COMMISSION_STATEMENT_READ']) {
  await configureScreen(FranchiseLedgerScreen, service, privileges, notifier);
  const fixture = TestBed.createComponent(FranchiseLedgerScreen);
  fixture.detectChanges();
  return { fixture, screen: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
}

describe('FranchiseLedgerScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.statement.mockReturnValue(of(STATEMENT));
    service.listLedgerEntries.mockReturnValue(of(pageOf([entry(), entry({ id: 'e2', amount: { code: 'INR', value: -100 }, reversesEntryId: 'e1', planVersion: null })], 2)));
  });

  it('opens on the statement and shows net, GST and gross per currency and the totals per party', async () => {
    const { screen, el } = await create();
    expect(service.statement).toHaveBeenCalledWith({ franchiseId: '', party: '', partyRef: '', from: '', to: '' });
    expect(service.listLedgerEntries).not.toHaveBeenCalled();
    expect(screen.tab()).toBe('statement');
    const summary = texts(el, 'table:first-of-type tbody tr td');
    expect(summary[0]).toBe('INR');
    expect(summary[1]).toContain('1,694.92');
    expect(summary[2]).toContain('305.08');
    expect(summary[3]).toContain('2,000.00');
    expect(texts(el, 'table:nth-of-type(2) tbody tr td')[1]).toBe('INR');
    expect(texts(el, 'table:nth-of-type(2) tbody tr td')[2]).toContain('677.96');
  });

  it('shows the entries tab with reversals and the plan version, newest first as the server sends them', async () => {
    const { screen, fixture, el } = await create();
    screen.select('entries');
    fixture.detectChanges();
    expect(service.listLedgerEntries).toHaveBeenCalledWith(expect.objectContaining({ party: '' }), 0, 20);
    expect(screen.entries()).toHaveLength(2);
    expect(el.textContent).toContain('adminFranchise.ledger.reversal');
    expect(el.textContent).toContain('adminFranchise.ledger.planVersion');
    expect(screen.total()).toBe(2);
    expect(screen.hasEntries()).toBe(true);
  });

  it('labels a company-run sale (no franchise) instead of a franchise code', async () => {
    service.listLedgerEntries.mockReturnValue(of(pageOf([entry({ id: 'e3', franchiseId: null, party: 'PROVIDER', partyRef: 'drv-1' })], 1)));
    const { screen, fixture, el } = await create();
    screen.select('entries');
    fixture.detectChanges();
    expect(texts(el, 'tbody tr td')).toContain('adminFranchise.ledger.companyRun');
  });

  it('shows only the tab the user may open', async () => {
    const entriesOnly = await create(['LEDGER_ENTRY_LIST']);
    expect(entriesOnly.screen.tab()).toBe('entries');
    expect(service.statement).not.toHaveBeenCalled();
    expect(service.listLedgerEntries).toHaveBeenCalled();
    expect(buttonsLabelled(entriesOnly.el, 'adminFranchise.ledger.statementTab')).toHaveLength(0);
    expect(buttonsLabelled(entriesOnly.el, 'adminFranchise.ledger.entriesTab')).toHaveLength(1);
    TestBed.resetTestingModule();
    vi.clearAllMocks();
    const statementOnly = await create(['COMMISSION_STATEMENT_READ']);
    expect(statementOnly.screen.tab()).toBe('statement');
    expect(buttonsLabelled(statementOnly.el, 'adminFranchise.ledger.entriesTab')).toHaveLength(0);
    statementOnly.screen.select('entries');
    expect(service.listLedgerEntries).not.toHaveBeenCalled(); // no privilege: no call
    expect(statementOnly.screen.entries()).toEqual([]);
    TestBed.resetTestingModule();
    vi.clearAllMocks();
    const none = await create([]);
    expect(service.statement).not.toHaveBeenCalled();
    expect(none.screen.statement()).toBeNull();
  });

  it('applies the filter from the first page, including the party and reference', async () => {
    const { screen } = await create();
    screen.select('entries');
    screen.goToPage(3);
    expect(service.listLedgerEntries).toHaveBeenLastCalledWith(expect.anything(), 2, 20);
    screen.filter.patchValue({ party: 'AGENT', partyRef: 'u7', eventType: 'PAYMENT', from: '2026-10-01', to: '2026-10-31' });
    screen.apply();
    expect(screen.page()).toBe(1);
    expect(service.listLedgerEntries).toHaveBeenLastCalledWith(
      { franchiseId: '', party: 'AGENT', partyRef: 'u7', eventType: 'PAYMENT', from: '2026-10-01', to: '2026-10-31' }, 0, 20);
    screen.changePageSize(50);
    expect(service.listLedgerEntries).toHaveBeenLastCalledWith(expect.anything(), 0, 50);
    screen.reset();
    expect(screen.filter.getRawValue().party).toBe('');
  });

  it('does not ask when "from" is after "to"', async () => {
    const { screen } = await create();
    service.statement.mockClear();
    screen.filter.patchValue({ from: '2026-11-01', to: '2026-10-01' });
    expect(screen.filter.errors).toEqual({ dateOrder: true });
    screen.apply();
    expect(service.statement).not.toHaveBeenCalled();
    expect(ledgerRangeValidator(new FormGroup({ from: new FormControl('2026-10-01'), to: new FormControl('') }))).toBeNull();
  });

  it('shows the failure of the statement and of the entries', async () => {
    service.statement.mockReturnValue(throwError(() => ({ status: 400, errorCode: 'INVALID', message: 'The "from" day is after the "to" day' })));
    const { screen } = await create();
    expect(screen.loadError()).toBe('The "from" day is after the "to" day');
    expect(screen.statement()).toBeNull();
    service.listLedgerEntries.mockReturnValue(throwError(() => ({ status: 500, message: '' })));
    screen.select('entries');
    expect(screen.entries()).toEqual([]);
    expect(screen.total()).toBe(0);
    expect(screen.loadError()).not.toBe('');
    service.listLedgerEntries.mockReturnValue(of(null));
    screen.load();
    expect(screen.total()).toBe(0);
    expect(screen.loadError()).toBe('');
  });

  it('says so when the statement has no lines', async () => {
    service.statement.mockReturnValue(of({ ...STATEMENT, lines: [], summaries: [], fromDay: null, toDay: null }));
    const { el } = await create();
    expect(el.textContent).toContain('adminFranchise.ledger.noStatement');
  });
});
