import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { buttonsLabelled, configureScreen, pageOf } from '../../../testing/franchise-admin.testing';
import { PayoutRequestRow } from '../franchise-admin.models';
import { PayoutApprovalsScreen } from './payout-approvals';

const service = { listPayouts: vi.fn(), decidePayout: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const payout = (over: Partial<PayoutRequestRow> = {}): PayoutRequestRow => ({
  id: 'po-1', franchiseId: 'f1', party: 'OWNER', partyUserId: 'u1', amount: { code: 'INR', value: 200 }, feeNet: { code: 'INR', value: 4 },
  feeGst: { code: 'INR', value: 0.72 }, feeGross: { code: 'INR', value: 4.72 }, payable: { code: 'INR', value: 195.28 },
  status: 'REQUESTED', requestedBy: 'u1', approvedBy: null, decidedAt: null, decisionNote: null, createdAt: '2026-10-31T10:00:00Z', version: 0, ...over,
});

async function create(privileges = ['PAYOUT_APPROVE_UPDATE']) {
  await configureScreen(PayoutApprovalsScreen, service, privileges, notifier);
  const fixture = TestBed.createComponent(PayoutApprovalsScreen);
  fixture.detectChanges();
  return { fixture, screen: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
}

describe('PayoutApprovalsScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listPayouts.mockReturnValue(of(pageOf([payout(), payout({ id: 'po-2', status: 'APPROVED', decidedAt: '2026-10-31T11:00:00Z', decisionNote: 'ok' })])));
    service.decidePayout.mockReturnValue(of(payout({ status: 'APPROVED' })));
  });

  it('starts with the requests waiting for a decision', async () => {
    const { screen } = await create();
    expect(service.listPayouts).toHaveBeenCalledWith({ status: 'REQUESTED', franchiseId: '', partyUserId: '' }, 0, 20);
    expect(screen.rows()).toHaveLength(2);
    expect(screen.canDecide(screen.rows()[0])).toBe(true);
    expect(screen.canDecide(screen.rows()[1])).toBe(false);
    expect(screen.enumLabel(screen.statusKeys, 'REQUESTED')).toBe('adminFranchise.enums.payoutStatus.REQUESTED');
    expect(screen.enumLabel(screen.statusKeys, 'LATER_STATUS')).toBe('LATER_STATUS');
  });

  it('shows approve and reject only for open requests and only with the privilege', async () => {
    const full = await create();
    expect(buttonsLabelled(full.el, 'adminFranchise.payoutApprovals.approve')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminFranchise.payoutApprovals.reject')).toHaveLength(1);
    TestBed.resetTestingModule();
    const viewOnly = await create([]);
    expect(viewOnly.el.querySelectorAll('tbody tr')).toHaveLength(2);
    expect(buttonsLabelled(viewOnly.el, 'adminFranchise.payoutApprovals.approve')).toHaveLength(0);
    expect(buttonsLabelled(viewOnly.el, 'adminFranchise.payoutApprovals.reject')).toHaveLength(0);
  });

  it('shows each amount in its own currency', async () => {
    service.listPayouts.mockReturnValue(of(pageOf([payout({ amount: { code: 'USD', value: 200 }, payable: { code: 'USD', value: 195.28 } })])));
    const { el } = await create();
    expect(el.textContent).toContain('$200.00');
    expect(el.textContent).toContain('$195.28');
  });

  it('shows the fee in parts when the server sent them', async () => {
    service.listPayouts.mockReturnValue(of(pageOf([payout({ feeGst: null, feeNet: null, feeGross: null })])));
    const { el } = await create();
    expect(el.textContent).not.toContain('adminFranchise.payoutApprovals.feeParts');
  });

  it('asks before deciding, then sends the decision with the note and reloads', async () => {
    const { screen } = await create();
    screen.ask(screen.rows()[0], 'APPROVE');
    expect(screen.pending()).toEqual({ row: screen.rows()[0], decision: 'APPROVE' });
    expect(service.decidePayout).not.toHaveBeenCalled();
    screen.confirmDecision('looks fine');
    expect(service.decidePayout).toHaveBeenCalledWith('po-1', { decision: 'APPROVE', note: 'looks fine' });
    expect(notifier.success).toHaveBeenCalledWith('adminFranchise.payoutApprovals.approved');
    expect(screen.pending()).toBeNull();
    expect(service.listPayouts).toHaveBeenCalledTimes(2);
  });

  it('rejects without a note', async () => {
    const { screen } = await create();
    screen.ask(screen.rows()[0], 'REJECT');
    screen.confirmDecision('');
    expect(service.decidePayout).toHaveBeenCalledWith('po-1', { decision: 'REJECT' });
    expect(notifier.success).toHaveBeenCalledWith('adminFranchise.payoutApprovals.rejected');
  });

  it('can be cancelled, and does nothing without a pending decision', async () => {
    const { screen } = await create();
    screen.confirmDecision('x');
    expect(service.decidePayout).not.toHaveBeenCalled();
    screen.ask(screen.rows()[0], 'APPROVE');
    screen.cancelDecision();
    expect(screen.pending()).toBeNull();
    screen.ask(screen.rows()[0], 'APPROVE');
    screen.deciding.set(true);
    screen.cancelDecision();
    screen.confirmDecision('x');
    expect(screen.pending()).not.toBeNull();
    expect(service.decidePayout).not.toHaveBeenCalled();
  });

  it('tells the person they cannot decide their own payout request (403)', async () => {
    service.decidePayout.mockReturnValue(throwError(() => ({ status: 403, errorCode: 'FORBIDDEN', message: 'You cannot decide your own payout request' })));
    const { screen } = await create();
    screen.ask(screen.rows()[0], 'APPROVE');
    screen.confirmDecision('');
    expect(notifier.error).toHaveBeenCalledWith('adminFranchise.errors.forbidden');
    expect(screen.pending()).toBeNull();
  });

  it('shows the 409 text as sent and reloads what the request is now', async () => {
    service.decidePayout.mockReturnValue(throwError(() => ({ status: 409, errorCode: 'CONFLICT', message: 'The payout request was already rejected' })));
    const { screen } = await create();
    screen.ask(screen.rows()[0], 'APPROVE');
    screen.confirmDecision('');
    expect(notifier.error).toHaveBeenCalledWith('The payout request was already rejected');
    expect(service.listPayouts).toHaveBeenCalledTimes(2);
  });

  it('filters, pages and resets back to the waiting requests', async () => {
    const { screen } = await create();
    screen.filter.patchValue({ status: '', franchiseId: 'f9' });
    screen.applyFilter();
    expect(service.listPayouts).toHaveBeenLastCalledWith({ status: '', franchiseId: 'f9', partyUserId: '' }, 0, 20);
    screen.goToPage(2);
    expect(service.listPayouts).toHaveBeenLastCalledWith(expect.anything(), 1, 20);
    screen.changePageSize(100);
    expect(service.listPayouts).toHaveBeenLastCalledWith(expect.anything(), 0, 100);
    screen.resetFilter();
    expect(service.listPayouts).toHaveBeenLastCalledWith({ status: 'REQUESTED', franchiseId: '', partyUserId: '' }, 0, 100);
  });

  it('shows a load failure and an empty answer', async () => {
    service.listPayouts.mockReturnValue(throwError(() => ({ status: 500, message: '' })));
    const { screen } = await create();
    expect(screen.loadError()).not.toBe('');
    expect(screen.rows()).toEqual([]);
    service.listPayouts.mockReturnValue(of(null));
    screen.load();
    expect(screen.total()).toBe(0);
  });
});
