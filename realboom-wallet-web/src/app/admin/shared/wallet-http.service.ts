import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { catchError, map, tap } from 'rxjs/operators';
import { PageView, QueryParams, UnwrappedError } from '../../shared/models/api-envelopes.models';
import { cleanParams, isUnwrappedError, toUnwrappedError, unwrapEnvelope } from '../../shared/utils/envelope.util';
import { WalletScopeService } from './wallet-scope.service';
import { IDEMPOTENCY_HEADER, WALLET_MAX_PAGE_SIZE, WALLET_SCOPE_PARAM, WALLET_SCOPE_READ_PATTERN } from './wallet.constants';
import { WalletPageResult } from './wallet.models';

/**
 * Thin HTTP client for Rider_WalletService. It answers `CommonResponseObject` like Train/Config, but takes PLAIN
 * request bodies (no `{ requestObject }` wrapper), zero-based `page` + `size` paging, and an `Idempotency-Key`
 * header on value-moving POSTs, so it does not go through EnvelopeHttpService. Failures are thrown as the same
 * {@link UnwrappedError} every other screen handles.
 */
@Injectable({ providedIn: 'root' })
export class WalletHttpService {
  private readonly http = inject(HttpClient);
  private readonly scope = inject(WalletScopeService);

  get<T>(url: string, params?: QueryParams): Observable<T> {
    if (!WALLET_SCOPE_READ_PATTERN.test(url.split('?')[0])) {
      return this.read<T>(url, params);
    }
    if (this.scope.resolved) {
      return this.read<T>(url, this.scope.allOrganizations ? { ...params, ...WALLET_SCOPE_PARAM } : params);
    }
    // not known yet: the first read asks for every organization together; only the platform organization gets it
    return this.read<T>(url, { ...params, ...WALLET_SCOPE_PARAM }).pipe(
      tap(() => this.scope.set(true)),
      catchError((err: unknown) => {
        if (!isUnwrappedError(err) || err.status !== 403) {
          return throwError(() => err);
        }
        this.scope.markOwnOnly();
        return this.read<T>(url, params);
      }),
    );
  }

  private read<T>(url: string, params?: QueryParams): Observable<T> {
    return this.http
      .get<unknown>(url, { params: this.params(params), observe: 'response' })
      .pipe(map((res) => this.open<T>(res)), catchError((err) => this.fail(err)));
  }

  /** Paged list; `uiPage` is one-based, the service is zero-based. */
  getPage<T>(url: string, uiPage: number, size: number, params?: QueryParams): Observable<PageView<T>> {
    const page = Math.max(1, Math.floor(uiPage) || 1) - 1;
    const query: QueryParams = { ...params, page, size: Math.min(Math.max(1, size), WALLET_MAX_PAGE_SIZE) };
    return this.get<WalletPageResult<T> | null>(url, query).pipe(map((raw) => toWalletPageView(raw, size)));
  }

  post<T, B>(url: string, body: B, idempotencyKey?: string): Observable<T> {
    return this.write<T>('POST', url, body, idempotencyKey);
  }

  put<T, B>(url: string, body: B, idempotencyKey?: string): Observable<T> {
    return this.write<T>('PUT', url, body, idempotencyKey);
  }

  private write<T>(method: 'POST' | 'PUT', url: string, body: unknown, idempotencyKey?: string): Observable<T> {
    const headers = idempotencyKey ? new HttpHeaders({ [IDEMPOTENCY_HEADER]: idempotencyKey }) : undefined;
    return this.http
      .request<unknown>(method, url, { body, headers, observe: 'response' })
      .pipe(map((res) => this.open<T>(res)), catchError((err) => this.fail(err)));
  }

  private open<T>(res: HttpResponse<unknown>): T {
    return unwrapEnvelope<T>('config', res.body, res.status);
  }

  private params(params?: QueryParams): HttpParams {
    return new HttpParams({ fromObject: cleanParams(params) });
  }

  private fail(err: unknown): Observable<never> {
    if (isUnwrappedError(err)) return throwError(() => err);
    if (err instanceof HttpErrorResponse) return throwError(() => toUnwrappedError(err.status, err.error));
    const message = err instanceof Error ? err.message : '';
    return throwError(() => ({ message, status: 0 }) satisfies UnwrappedError);
  }
}

/** Wallet `PageResult` (zero-based `page`) -> one-based {@link PageView}. */
export function toWalletPageView<T>(raw: WalletPageResult<T> | null | undefined, requestedSize: number): PageView<T> {
  const items = raw?.content ?? [];
  const total = raw?.totalElements ?? items.length;
  const pageSize = raw?.size || requestedSize;
  return {
    items,
    total,
    page: (raw?.page ?? 0) + 1,
    pageSize,
    totalPages: raw?.totalPages ?? Math.max(1, Math.ceil(total / Math.max(pageSize, 1))),
  };
}
