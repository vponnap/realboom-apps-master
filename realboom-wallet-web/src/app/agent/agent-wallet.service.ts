import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { RouAmount } from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import { SessionStore } from '../core/services/session-store.service';
import { AGENT_WALLET_API, APPS_TOKEN_CLAIM, IDEMPOTENCY_KEY_HEADER } from './agent-wallet.constants';
import {
  AgentCustomer,
  CustomerStatement,
  CustomerStatementMonths,
  AgentEarningsFilters,
  AgentLoadRequest,
  MyWallet,
  TeamMovementFilters,
  TeamMovementView,
  TeamDistributionRequest,
  TeamMember,
  AgentApp,
  CashHandover,
  CashHandoverSummary,
  AgentSummary,
  AgentTransactionFilters,
  CustomerLookup,
  EntryView,
  JournalView,
  WalletEnvelope,
  WalletPage,
} from './agent-wallet.models';
import { dayEndIso, dayStartIso, onboardedGrantedApps } from './agent-wallet.utils';

/** Raised when the wallet API answers 2xx without a usable `responseObject`. */
export class WalletEmptyResponseError extends Error {
  constructor(readonly errorCode: string | null) {
    super(errorCode ?? 'EMPTY_RESPONSE');
  }
}

/**
 * The agent's side of Rider_WalletService (`/api/v1/wallet/agent/**` through the gateway): own float and earnings,
 * own ledger, linked customers, customer lookup and loading credits into a customer. The service takes the agent
 * from the bearer token, so no user id is ever sent.
 */
@Injectable({ providedIn: 'root' })
export class AgentWalletService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionStore);
  private readonly base = environment.walletApiUrl;

  /** Float balance, credit limit, available amount, earnings and per-app totals. */
  summary(): Observable<AgentSummary> {
    return this.http.get<WalletEnvelope<AgentSummary>>(this.url(AGENT_WALLET_API.summary)).pipe(map(unwrap));
  }

  /** The registered apps credits can be added in (enabled and allowed to issue), each with whether the agent holds it. */
  issuingApps(): Observable<AgentApp[]> {
    return this.http.get<WalletEnvelope<AgentApp[]>>(this.url(AGENT_WALLET_API.apps)).pipe(map(unwrap));
  }

  /**
   * Codes of the apps registered in the wallet (enabled, may issue) that this agent is granted, for app filters and
   * pickers. Empty when the registry cannot be read: a screen never falls back to an unregistered or default list.
   */
  onboardedAppCodes(): Observable<string[]> {
    return this.issuingApps().pipe(
      map((apps) => onboardedGrantedApps(apps).map((a) => a.appCode)),
      catchError(() => of([] as string[])),
    );
  }

  /** My cash in hand, what is waiting to be handed over, and my handover requests. */
  cashHandovers(): Observable<CashHandoverSummary> {
    return this.http.get<WalletEnvelope<CashHandoverSummary>>(this.url(AGENT_WALLET_API.cashHandovers)).pipe(map(unwrap));
  }

  /** Asks to hand cash over; the key makes a retry the same request. */
  requestHandover(body: { amount: RouAmount; note?: string }, idempotencyKey: string): Observable<CashHandover> {
    return this.http
      .post<WalletEnvelope<CashHandover>>(this.url(AGENT_WALLET_API.cashHandovers), body, { headers: { [IDEMPOTENCY_KEY_HEADER]: idempotencyKey } })
      .pipe(map(unwrap));
  }

  cancelHandover(id: string): Observable<CashHandover> {
    return this.http.post<WalletEnvelope<CashHandover>>(this.url(AGENT_WALLET_API.cashHandoverCancel(id)), {}).pipe(map(unwrap));
  }

  /** One page of the float or earnings ledger, newest first. */
  transactions(filters: AgentTransactionFilters, page: number, size: number): Observable<WalletPage<EntryView>> {
    const params = withOptional(pageParams(page, size).set('account', filters.account), {
      app: filters.app,
      direction: filters.direction,
      from: dayStartIso(filters.from),
      to: dayEndIso(filters.to),
    });
    return this.http
      .get<WalletEnvelope<WalletPage<EntryView>>>(this.url(AGENT_WALLET_API.transactions), { params })
      .pipe(map((res) => unwrapPage(res, page, size)));
  }

  /** One page of the customers linked to this agent, with what they loaded, consumed and generated. */
  customers(page: number, size: number): Observable<WalletPage<AgentCustomer>> {
    return this.http
      .get<WalletEnvelope<WalletPage<AgentCustomer>>>(this.url(AGENT_WALLET_API.customers), { params: pageParams(page, size) })
      .pipe(map((res) => unwrapPage(res, page, size)));
  }

  /** One month of a linked customer's wallet: opening and closing balance, credit/debit totals and the lines. */
  customerStatement(customerUserId: string, month: string | null, page: number, size: number): Observable<CustomerStatement> {
    const params = withOptional(pageParams(page, size), { month: month ?? undefined });
    return this.http
      .get<WalletEnvelope<CustomerStatement>>(this.url(AGENT_WALLET_API.customerStatement(customerUserId)), { params })
      .pipe(map(unwrap));
  }

  /** The months in which a linked customer's wallet has activity, newest first. */
  customerStatementMonths(customerUserId: string): Observable<CustomerStatementMonths> {
    return this.http
      .get<WalletEnvelope<CustomerStatementMonths>>(this.url(AGENT_WALLET_API.customerStatementMonths(customerUserId)))
      .pipe(map(unwrap));
  }

  /** One page of commission entries. */
  earnings(filters: AgentEarningsFilters, page: number, size: number): Observable<WalletPage<EntryView>> {
    const params = withOptional(pageParams(page, size), {
      app: filters.app,
      from: dayStartIso(filters.from),
      to: dayEndIso(filters.to),
    });
    return this.http
      .get<WalletEnvelope<WalletPage<EntryView>>>(this.url(AGENT_WALLET_API.earnings), { params })
      .pipe(map((res) => unwrapPage(res, page, size)));
  }

  /** Customers matching a phone number or email (masked contact details and user id only). */
  lookupCustomers(query: string): Observable<CustomerLookup[]> {
    const params = new HttpParams().set('q', query.trim());
    return this.http
      .get<WalletEnvelope<CustomerLookup[]>>(this.url(AGENT_WALLET_API.customerLookup), { params })
      .pipe(map((res) => res.responseObject ?? []));
  }

  /**
   * Loads credits from the agent's float into a customer. {@code idempotencyKey} must be the same for every retry
   * of one submission, so a retry after a lost response returns the original journal instead of loading twice.
   */
  load(request: AgentLoadRequest, idempotencyKey: string): Observable<JournalView> {
    const headers = new HttpHeaders({ [IDEMPOTENCY_KEY_HEADER]: idempotencyKey });
    return this.http
      .post<WalletEnvelope<JournalView>>(this.url(AGENT_WALLET_API.loads), request, { headers })
      .pipe(map(unwrap));
  }

  /** The people who report to the signed-in manager (the only people they may share credits with). */
  team(): Observable<TeamMember[]> {
    return this.http.get<WalletEnvelope<TeamMember[]>>(this.url(AGENT_WALLET_API.team)).pipe(map((res) => res.responseObject ?? []));
  }

  /** Where the signed-in manager's credits went down their team, optionally for one app and a date range. */
  teamMovement(filters: TeamMovementFilters): Observable<TeamMovementView> {
    const params = withOptional(new HttpParams(), {
      app: filters.app,
      from: filters.from ? dayStartIso(filters.from) : undefined,
      to: filters.to ? dayEndIso(filters.to) : undefined,
    });
    return this.http.get<WalletEnvelope<TeamMovementView>>(this.url(AGENT_WALLET_API.teamMovement), { params }).pipe(map(unwrap));
  }

  /** The signed-in user's own wallet, for the balance hint on the team screen. */
  myWallet(): Observable<MyWallet> {
    return this.http.get<WalletEnvelope<MyWallet>>(this.url(AGENT_WALLET_API.myWallet)).pipe(map(unwrap));
  }

  /**
   * Shares credits from the signed-in manager's wallet with people on their team, in one journal. The idempotency key
   * must be the same for every retry of one submission, so a retry can never pay the team twice.
   */
  distribute(request: TeamDistributionRequest, idempotencyKey: string): Observable<JournalView> {
    const headers = new HttpHeaders({ [IDEMPOTENCY_KEY_HEADER]: idempotencyKey });
    return this.http
      .post<WalletEnvelope<JournalView>>(this.url(AGENT_WALLET_API.teamDistributions), request, { headers })
      .pipe(map(unwrap));
  }

  /** A fresh idempotency key for a new load attempt. */
  newIdempotencyKey(): string {
    return crypto.randomUUID();
  }

  /**
   * The app codes this agent is granted, from the `apps` claim of the UAM access token (the wallet API checks the
   * same claim on every load). Empty when there is no token or the claim cannot be read.
   */
  grantedApps(): string[] {
    try {
      const token = this.session.accessToken;
      const payload = token?.split('.')[1];
      if (!payload) return [];
      const binary = atob(payload.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(payload.length / 4) * 4, '='));
      const json = new TextDecoder().decode(Uint8Array.from(binary, (c) => c.charCodeAt(0)));
      const claims: unknown = JSON.parse(json);
      const apps = claims && typeof claims === 'object' ? (claims as Record<string, unknown>)[APPS_TOKEN_CLAIM] : null;
      return Array.isArray(apps) ? apps.filter((app): app is string => typeof app === 'string' && app.length > 0) : [];
    } catch {
      return [];
    }
  }

  private url(path: string): string {
    return `${this.base}${path}`;
  }
}

function pageParams(page: number, size: number): HttpParams {
  return new HttpParams().set('page', page).set('size', size);
}

/** Adds each non-empty value as a query parameter. */
function withOptional(params: HttpParams, optional: Record<string, string | undefined>): HttpParams {
  return Object.entries(optional).reduce((acc, [key, value]) => (value ? acc.set(key, value) : acc), params);
}

function unwrap<T>(res: WalletEnvelope<T>): T {
  if (res.responseObject === null || res.responseObject === undefined) {
    throw new WalletEmptyResponseError(res.errorCode ?? null);
  }
  return res.responseObject;
}

function unwrapPage<T>(res: WalletEnvelope<WalletPage<T>>, page: number, size: number): WalletPage<T> {
  return res.responseObject ?? { content: [], page, size, totalElements: 0, totalPages: 0 };
}
