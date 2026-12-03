import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA, Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouAmount, RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { PrivilegeStub } from '../../../testing/component-test.helpers';
import { NotificationService } from '../../shared/services/notification-service';
import { DriverPayoutRow, OfflineHolding, SpringPage } from '../cash-ops.models';
import { CashOpsService } from '../cash-ops.service';
import { DriverPayoutsScreen } from './driver-payouts';
import { OfflineHandoverScreen } from './offline-handover';
import { LedgerCheckScreen } from './ledger-check';

const service = {
  listPayouts: vi.fn(), processPayout: vi.fn(), recordHandover: vi.fn(), checkLedger: vi.fn(), listHoldings: vi.fn(), listNightlyRuns: vi.fn(),
  nightlyRun: vi.fn(),
};
const notifier = { success: vi.fn(), error: vi.fn() };

const row = (over: Partial<DriverPayoutRow> = {}): DriverPayoutRow => ({
  id: 'po-1', driverId: 'drv-1', requestedAmount: { code: 'INR', value: 250 }, status: 'PENDING', accountNumber: '****1234', bankName: 'Test Bank',
  utrNumber: null, adminNotes: null, requestedAt: '2026-11-07T10:00:00', processedAt: null, ...over,
});
const pageOf = (rows: DriverPayoutRow[]): SpringPage<DriverPayoutRow> => ({ content: rows, totalElements: rows.length, number: 0, size: 20 });

async function create<T>(screen: Type<T>, privileges: string[]) {
  await TestBed.configureTestingModule({
    declarations: [screen],
    imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
    schemas: [NO_ERRORS_SCHEMA],
    providers: [
      provideRouter([]),
      { provide: CashOpsService, useValue: service },
      { provide: NotificationService, useValue: notifier },
      { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub(privileges) },
    ],
  }).compileComponents();
  const fixture = TestBed.createComponent(screen);
  fixture.detectChanges();
  return { fixture, screen: fixture.componentInstance as T, el: fixture.nativeElement as HTMLElement };
}

describe('DriverPayoutsScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listPayouts.mockReturnValue(of(pageOf([row(), row({ id: 'po-2', status: 'COMPLETED', utrNumber: 'UTR9' })])));
  });

  it('opens on the pending payouts, newest first from page one', async () => {
    const { screen } = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST']);
    expect(service.listPayouts).toHaveBeenCalledWith('PENDING', 0, 20);
    expect(screen.rows()).toHaveLength(2);
    expect(screen.total()).toBe(2);
  });

  it('shows mark paid and reject only to staff who may update, and only on pending payouts', async () => {
    const viewer = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST']);
    expect(viewer.el.textContent).not.toContain('adminCashOps.payouts.markPaid');
    TestBed.resetTestingModule();

    const updater = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST', 'DRIVER_PAYOUT_UPDATE']);
    expect(updater.el.querySelectorAll('button.btn-outline-success')).toHaveLength(1);
    expect(updater.screen.canDecide(row({ status: 'REJECTED' }))).toBe(false);
  });

  it('marks a payout paid with the bank reference and reloads', async () => {
    service.processPayout.mockReturnValue(of(row({ status: 'COMPLETED' })));
    const { screen } = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST', 'DRIVER_PAYOUT_UPDATE']);
    screen.ask(row(), 'COMPLETED');
    screen.confirmDecision('UTR123');
    expect(service.processPayout).toHaveBeenCalledWith('po-1', { status: 'COMPLETED', utrNumber: 'UTR123' });
    expect(notifier.success).toHaveBeenCalledWith('adminCashOps.payouts.completed');
    expect(service.listPayouts).toHaveBeenCalledTimes(2);
    expect(screen.pending()).toBeNull();
  });

  it('rejects with an optional note, and a payout someone else processed (409) is reloaded', async () => {
    service.processPayout.mockReturnValueOnce(of(row({ status: 'REJECTED' })));
    const { screen } = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST', 'DRIVER_PAYOUT_UPDATE']);
    screen.ask(row(), 'REJECTED');
    screen.confirmDecision('');
    expect(service.processPayout).toHaveBeenCalledWith('po-1', { status: 'REJECTED' });

    service.processPayout.mockReturnValueOnce(throwError(() => ({ status: 409, error: { message: 'already processed' } })));
    screen.ask(row(), 'REJECTED');
    screen.confirmDecision('wrong account');
    expect(service.processPayout).toHaveBeenLastCalledWith('po-1', { status: 'REJECTED', note: 'wrong account' });
    expect(notifier.error).toHaveBeenCalled();
    expect(service.listPayouts).toHaveBeenCalledTimes(3);
  });

  it('shows the failure of the list', async () => {
    service.listPayouts.mockReturnValue(throwError(() => ({ status: 503 })));
    const { screen } = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST']);
    expect(screen.rows()).toEqual([]);
    expect(screen.loadError()).not.toBe('');
  });

  it('shows a status by its label and an unknown one as it is', async () => {
    const { screen } = await create(DriverPayoutsScreen, ['DRIVER_PAYOUT_LIST']);
    expect(screen.statusLabel('COMPLETED')).toBe('adminCashOps.payouts.status.COMPLETED');
    expect(screen.statusLabel('ON_HOLD')).toBe('ON_HOLD');
  });
});

describe('OfflineHandoverScreen', () => {
  beforeEach(() => vi.clearAllMocks());

  const fill = (screen: OfflineHandoverScreen, over: Partial<Record<string, unknown>> = {}) =>
    screen.form.setValue({ collectorUserId: ' agent-1 ', appCode: 'MATRIMONY', amount: 300, reference: ' R-17 ', note: '', ...over } as never);

  it('records the handover keyed by its receipt and clears the form', async () => {
    service.recordHandover.mockReturnValue(of({ journalId: 'j-1', journalType: 'OFFLINE_SALE_HANDOVER', replayed: false }));
    const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_HANDOVER_CREATE']);
    fill(screen);
    screen.submit();
    expect(service.recordHandover).toHaveBeenCalledWith({
      collectorUserId: 'agent-1', appCode: 'MATRIMONY', amount: { code: 'INR', value: 300 }, reference: 'R-17',
    });
    expect(notifier.success).toHaveBeenCalledWith('adminCashOps.handover.recorded');
    expect(screen.last()?.journalId).toBe('j-1');
    expect(screen.form.getRawValue().reference).toBe('');
  });

  it('says so when the receipt was already recorded', async () => {
    service.recordHandover.mockReturnValue(of({ journalId: 'j-1', journalType: 'OFFLINE_SALE_HANDOVER', replayed: true }));
    const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_HANDOVER_CREATE']);
    fill(screen);
    screen.submit();
    expect(notifier.success).toHaveBeenCalledWith('adminCashOps.handover.alreadyRecorded');
  });

  it('sends nothing for a missing agent, receipt or a bad amount, and shows the wallet refusal', async () => {
    const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_HANDOVER_CREATE']);
    fill(screen, { collectorUserId: '' });
    screen.submit();
    fill(screen, { amount: 0 });
    screen.submit();
    fill(screen, { amount: 1.234 });
    screen.submit();
    expect(service.recordHandover).not.toHaveBeenCalled();
    expect(screen.invalid('amount')).toBe(true);

    service.recordHandover.mockReturnValue(throwError(() => ({ status: 409, error: { errorCode: 'INSUFFICIENT_BALANCE' } })));
    fill(screen);
    screen.submit();
    expect(notifier.error).toHaveBeenCalled();
  });

  it('hides the button from staff who may not record a handover', async () => {
    const { el } = await create(OfflineHandoverScreen, []);
    expect(el.querySelector('button[type="submit"]')).toBeNull();
    expect(service.listHoldings).not.toHaveBeenCalled();
    expect(el.querySelector('.oh-holdings')).toBeNull();
  });

  describe('cash still held by agents', () => {
    const holding: OfflineHolding = {
      collectorUserId: 'agent-1', appCode: 'MATRIMONY', collected: { code: 'INR', value: 500 }, handedOver: { code: 'INR', value: 125.5 },
      held: { code: 'INR', value: 374.5 }, lastMovedAt: '2026-11-08T10:00:00Z',
    };
    const pageOf = (rows: unknown[], total = rows.length) => ({ content: rows, page: 0, size: 20, totalElements: total, totalPages: 1 });

    it('lists the agents still holding cash, and a row fills the form with the agent and what they hold', async () => {
      service.listHoldings.mockReturnValue(of(pageOf([holding])));
      const { screen, el } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_SALES_HELD_LIST', 'WALLET_OFFLINE_HANDOVER_CREATE']);

      expect(service.listHoldings).toHaveBeenCalledWith('MATRIMONY', true, 0, 20);
      expect(el.querySelectorAll('.oh-holdings tbody tr')).toHaveLength(1);
      screen.use(holding);
      expect(screen.form.getRawValue()).toMatchObject({ collectorUserId: 'agent-1', appCode: 'MATRIMONY', amount: 374.5 });
      expect(el.querySelector('.oh-holdings tbody tr')?.textContent).toContain('374.50');
    });

    it('hands over in the currency of the row taken into the form, and does not offer a row that holds nothing', async () => {
      const usd: OfflineHolding = { ...holding, held: { code: 'USD', value: 20 } };
      service.listHoldings.mockReturnValue(of(pageOf([usd])));
      service.recordHandover.mockReturnValue(of({ journalId: 'j-2', journalType: 'OFFLINE_SALE_HANDOVER', replayed: false }));
      const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_SALES_HELD_LIST', 'WALLET_OFFLINE_HANDOVER_CREATE']);
      screen.use(usd);
      screen.form.patchValue({ reference: 'R-2' });
      screen.submit();
      expect(service.recordHandover).toHaveBeenCalledWith(expect.objectContaining({ amount: { code: 'USD', value: 20 } }));
      expect(screen.currency()).toBe('INR'); // back to the organisation currency after the form is cleared

      expect(screen.holdsCash({ ...holding, held: { code: 'INR', value: 0 } })).toBe(false);
      expect(screen.holdsCash({ ...holding, held: 12 as unknown as RouAmount })).toBe(true); // a legacy bare number still reads
      expect(screen.holdsCash({ ...holding, held: null })).toBe(false);
      screen.use({ ...holding, held: null });
      expect(screen.form.getRawValue().amount).toBeNull();
    });

    it('reloads after a handover, and can show agents who handed everything over', async () => {
      service.listHoldings.mockReturnValue(of(pageOf([holding])));
      service.recordHandover.mockReturnValue(of({ journalId: 'j-1', journalType: 'OFFLINE_SALE_HANDOVER', replayed: false }));
      const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_SALES_HELD_LIST', 'WALLET_OFFLINE_HANDOVER_CREATE']);
      screen.use(holding);
      screen.form.patchValue({ reference: 'R-1' });
      screen.submit();
      expect(service.listHoldings).toHaveBeenCalledTimes(2);

      screen.setHeldOnly(false);
      expect(service.listHoldings).toHaveBeenLastCalledWith('MATRIMONY', false, 0, 20);
    });

    it('pages, and shows a failure of the list', async () => {
      service.listHoldings.mockReturnValue(of(pageOf([holding], 45)));
      const { screen } = await create(OfflineHandoverScreen, ['WALLET_OFFLINE_SALES_HELD_LIST']);
      expect(screen.hasNextPage()).toBe(true);
      screen.loadHoldings(2);
      expect(service.listHoldings).toHaveBeenLastCalledWith('MATRIMONY', true, 2, 20);

      service.listHoldings.mockReturnValue(throwError(() => ({ status: 503 })));
      screen.loadHoldings();
      expect(screen.holdings()).toEqual([]);
      expect(screen.holdingsError()).not.toBe('');
    });
  });
});

describe('LedgerCheckScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.checkLedger.mockReturnValue(of({
      from: '2026-11-01T00:00:00Z', to: '2026-11-08T00:00:00Z', checked: 3, matched: 1, notInWallet: 1, different: 1, truncated: false,
      events: [{ eventId: 'e3', eventType: 'RIDE_COMPLETED', outcome: 'DIFFERENT', differences: ['PLATFORM/-: 11.00 in Wallet, 10.00 in the ledger'] }],
    }));
  });

  it('checks the last seven days on opening and shows the totals and what does not match', async () => {
    const { screen, el } = await create(LedgerCheckScreen, ['FRANCHISE_SALE_CHECK_LIST']);
    expect(service.checkLedger).toHaveBeenCalledTimes(1);
    const [from, to] = service.checkLedger.mock.calls[0] as [string, string];
    expect(new Date(to).getTime() - new Date(from).getTime()).toBeGreaterThanOrEqual(7 * 86_400_000);
    expect(screen.report()?.different).toBe(1);
    expect(el.textContent).toContain('PLATFORM/-: 11.00 in Wallet, 10.00 in the ledger');
    expect(screen.outcomeLabel('DIFFERENT')).toBe('adminCashOps.ledgerCheck.outcome.DIFFERENT');
    expect(screen.outcomeLabel('LATER')).toBe('LATER');
  });

  it('refuses a window that ends before it starts, and shows a failure', async () => {
    const { screen } = await create(LedgerCheckScreen, ['FRANCHISE_SALE_CHECK_LIST']);
    screen.window.setValue({ fromDay: '2026-11-08', toDay: '2026-11-01' });
    screen.check();
    expect(service.checkLedger).toHaveBeenCalledTimes(1);
    expect(screen.loadError()).toBe('adminCashOps.ledgerCheck.badWindow');

    service.checkLedger.mockReturnValue(throwError(() => ({ status: 503 })));
    screen.window.setValue({ fromDay: '2026-11-01', toDay: '2026-11-08' });
    screen.check();
    expect(screen.report()).toBeNull();
    expect(screen.loadError()).not.toBe('');
  });

  const nightly = {
    id: 'run-1', businessDay: '2026-11-09', status: 'MISMATCHED', attempts: 1, startedAt: '2026-11-10T03:00:00Z', finishedAt: '2026-11-10T03:00:05Z',
    franchiseEvents: 3, walletEvents: 3, matched: 2, mismatches: 1, truncated: false, failureReason: null,
  };

  it('does not ask for the nightly runs without the privilege to list them', async () => {
    const { el } = await create(LedgerCheckScreen, ['FRANCHISE_SALE_CHECK_LIST']);
    expect(service.listNightlyRuns).not.toHaveBeenCalled();
    expect(el.textContent).not.toContain('adminCashOps.ledgerCheck.nightly.title');
  });

  it('lists the nightly runs, and only staff who may read one can open it', async () => {
    service.listNightlyRuns.mockReturnValue(of({ items: [nightly], page: 0, size: 14, totalElements: 1 }));
    const viewer = await create(LedgerCheckScreen, ['FRANCHISE_SALE_CHECK_LIST', 'FRANCHISE_SALE_RECONCILIATION_LIST']);
    expect(service.listNightlyRuns).toHaveBeenCalledWith(0, 14);
    expect(viewer.screen.runs()).toHaveLength(1);
    expect(viewer.el.textContent).toContain('2026-11-09');
    expect(viewer.el.textContent).not.toContain('adminCashOps.ledgerCheck.nightly.view');
    viewer.screen.open(nightly);
    expect(service.nightlyRun).not.toHaveBeenCalled();
    expect(viewer.screen.runStatusLabel('FAILED')).toBe('adminCashOps.ledgerCheck.nightly.statusLabel.FAILED');
    expect(viewer.screen.runStatusLabel('LATER')).toBe('LATER');
    TestBed.resetTestingModule();

    service.nightlyRun.mockReturnValue(of({
      run: nightly,
      verticals: [{ vertical: 'RIDE_COMPLETED', franchiseCount: 3, franchiseGross: 300, walletCount: 3, walletGross: 320, matched: 2, mismatched: 1 }],
      mismatches: { items: [{ eventId: 'ride-3', vertical: 'RIDE_COMPLETED', type: 'AMOUNT_DIFFERS', franchiseGross: 100, walletGross: 120,
        detail: 'gross 120.00 in Wallet, 100.00 in Franchise' }], page: 0, size: 100, totalElements: 1 },
    }));
    const reader = await create(LedgerCheckScreen,
      ['FRANCHISE_SALE_CHECK_LIST', 'FRANCHISE_SALE_RECONCILIATION_LIST', 'FRANCHISE_SALE_RECONCILIATION_READ']);
    reader.screen.open(nightly);
    reader.fixture.detectChanges();
    expect(service.nightlyRun).toHaveBeenCalledWith('run-1', 0, 100);
    expect(reader.el.textContent).toContain('gross 120.00 in Wallet, 100.00 in Franchise');
    expect(reader.screen.mismatchLabel('AMOUNT_DIFFERS')).toBe('adminCashOps.ledgerCheck.nightly.mismatchLabel.AMOUNT_DIFFERS');
    reader.screen.closeRun();
    expect(reader.screen.openRun()).toBeNull();
  });

  it('shows a failure to load the nightly runs or one run', async () => {
    service.listNightlyRuns.mockReturnValue(throwError(() => ({ status: 503 })));
    service.nightlyRun.mockReturnValue(throwError(() => ({ status: 404 })));
    const { screen } = await create(LedgerCheckScreen,
      ['FRANCHISE_SALE_CHECK_LIST', 'FRANCHISE_SALE_RECONCILIATION_LIST', 'FRANCHISE_SALE_RECONCILIATION_READ']);
    expect(screen.runsError()).not.toBe('');
    screen.open(nightly);
    expect(screen.openRun()).toBeNull();
    expect(screen.runError()).not.toBe('');
  });
});
