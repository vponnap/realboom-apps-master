import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { FranchiseSearchApiService } from '../shared/services/franchise-search-api.service';
import { Observable, map } from 'rxjs';
import {
  DRIVER_PAYOUTS_URL, HANDOVER_KEY_PREFIX, IDEMPOTENCY_KEY_HEADER, LEDGER_CHECK_URL, NIGHTLY_CHECKS_URL, OFFLINE_HANDOVERS_URL, OFFLINE_HOLDINGS_URL,
} from './cash-ops.constants';
import {
  DriverPayoutRow, FranchiseEnvelope, FranchisePage, HandoverJournal, LedgerCheckReport, NightlyRun, NightlyRunDetail, OfflineHandoverRequest,
  ProcessPayoutRequest, SpringPage, OfflineHolding, WalletEnvelope, WalletPage,
} from './cash-ops.models';

/**
 * Calls of the cash operation screens: the driver payout requests (Rider_DriverEarningsService answers plain JSON) and the
 * offline sales cash handover (Rider_WalletService answers its envelope and needs an idempotency key, one per receipt).
 */
@Injectable({ providedIn: 'root' })
export class CashOpsService {
  private readonly http = inject(HttpClient);

  /** One page (zero-based) of payout requests, newest first; an empty status means every status. */
  listPayouts(status: string, page: number, size: number): Observable<SpringPage<DriverPayoutRow>> {
    let params = new HttpParams().set('page', Math.max(page, 0)).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<SpringPage<DriverPayoutRow>>(DRIVER_PAYOUTS_URL, { params });
  }

  processPayout(id: string, request: ProcessPayoutRequest): Observable<DriverPayoutRow> {
    return this.http.put<DriverPayoutRow>(`${DRIVER_PAYOUTS_URL}/${encodeURIComponent(id)}/status`, request);
  }

  /** Keyed by the receipt, so sending the same receipt again (a retry after a timeout) books nothing twice. */
  recordHandover(request: OfflineHandoverRequest): Observable<HandoverJournal> {
    const headers = new HttpHeaders({ [IDEMPOTENCY_KEY_HEADER]: HANDOVER_KEY_PREFIX + request.reference });
    return this.http.post<WalletEnvelope<HandoverJournal>>(OFFLINE_HANDOVERS_URL, request, { headers })
      .pipe(map((answer) => answer.responseObject));
  }

  /** The offline sales cash each agent of the organization still holds (most held first). */
  listHoldings(appCode: string, heldOnly: boolean, page: number, size: number): Observable<WalletPage<OfflineHolding>> {
    const params = new HttpParams().set('appCode', appCode).set('heldOnly', String(heldOnly)).set('page', page).set('size', size);
    return this.http.get<WalletEnvelope<WalletPage<OfflineHolding>>>(OFFLINE_HOLDINGS_URL, { params })
      .pipe(map((answer) => answer.responseObject));
  }

  /** The ledger-versus-Wallet comparison of the caller's organization over [from, to) (ISO instants). */
  checkLedger(from: string, to: string): Observable<LedgerCheckReport> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<FranchiseEnvelope<LedgerCheckReport>>(LEDGER_CHECK_URL, { params }).pipe(map((answer) => answer.responseObject));
  }

  /** One page (zero-based) of the organization's nightly reconciliation runs, newest day first. */
  listNightlyRuns(page: number, size: number): Observable<FranchisePage<NightlyRun>> {
    return new FranchiseSearchApiService(this.http).page<NightlyRun>('FRANCHISE_SALE_RECONCILIATION', {}, page, size);
  }

  /** One nightly run with its per-vertical totals and one page of its mismatches. */
  nightlyRun(runId: string, page: number, size: number): Observable<NightlyRunDetail> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<FranchiseEnvelope<NightlyRunDetail>>(`${NIGHTLY_CHECKS_URL}/${encodeURIComponent(runId)}`, { params })
      .pipe(map((answer) => answer.responseObject));
  }
}
