import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DRIVER_PAYOUTS_URL, OFFLINE_HANDOVERS_URL } from './cash-ops.constants';
import { CashOpsService } from './cash-ops.service';

/** The cash operation calls on the wire: paths, page, the decision body, and the handover keyed by its receipt. */
describe('CashOpsService', () => {
  let service: CashOpsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(CashOpsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists a page of payouts, with the status only when one is chosen', () => {
    service.listPayouts('PENDING', 2, 50).subscribe();
    const filtered = http.expectOne((r) => r.url === DRIVER_PAYOUTS_URL);
    expect(filtered.request.params.get('status')).toBe('PENDING');
    expect(filtered.request.params.get('page')).toBe('2');
    expect(filtered.request.params.get('size')).toBe('50');
    filtered.flush({ content: [], totalElements: 0, number: 2, size: 50 });

    service.listPayouts('', -1, 20).subscribe();
    const all = http.expectOne((r) => r.url === DRIVER_PAYOUTS_URL);
    expect(all.request.params.has('status')).toBe(false);
    expect(all.request.params.get('page')).toBe('0');
    all.flush({ content: [], totalElements: 0, number: 0, size: 20 });
  });

  it('sends the decision to the payout', () => {
    service.processPayout('po/1', { status: 'COMPLETED', utrNumber: 'UTR1' }).subscribe();
    const req = http.expectOne(`${DRIVER_PAYOUTS_URL}/po%2F1/status`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ status: 'COMPLETED', utrNumber: 'UTR1' });
    req.flush({});
  });

  it('records a handover keyed by its receipt and opens the wallet envelope', () => {
    let journalId = '';
    service.recordHandover({ collectorUserId: 'agent-1', appCode: 'MATRIMONY', amount: { code: 'INR', value: 300 }, reference: 'R-17' })
      .subscribe((journal) => (journalId = journal.journalId));
    const req = http.expectOne(OFFLINE_HANDOVERS_URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get('Idempotency-Key')).toBe('offline-handover:R-17');
    expect(req.request.body.amount).toEqual({ code: 'INR', value: 300 });
    req.flush({ success: true, responseObject: { journalId: 'j-1', journalType: 'OFFLINE_SALE_HANDOVER' } });
    expect(journalId).toBe('j-1');
  });
});
