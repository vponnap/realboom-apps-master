import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { CUSTOMERS_ADMIN_URL } from '../shared/constants/service-urls.constants';
import { PageView } from '../shared/models/api-envelopes.models';
import { toUnwrappedError } from '../shared/utils/envelope.util';
import { AdminCustomer, AdminCustomerPage, AdminCustomerStats, BlockCustomerBody, UnblockCustomerBody } from './customers.models';

/**
 * Staff customer administration of Rider_CustomerService. That service answers plain bodies (no envelope) and
 * plain `{ error }` failures, so this service does not use EnvelopeHttpService; failures are converted to the
 * same UnwrappedError so ApiErrorService shows them like every other screen's.
 */
@Injectable({ providedIn: 'root' })
export class CustomersService {
  private readonly http = inject(HttpClient);

  /** `page` is the one-based UI page; the server is zero-based. */
  list(page: number, pageSize: number, search?: string, status?: string): Observable<PageView<AdminCustomer>> {
    let params = new HttpParams().set('page', Math.max(1, page) - 1).set('size', pageSize);
    if (search?.trim()) params = params.set('search', search.trim());
    if (status) params = params.set('status', status);
    return this.http.get<AdminCustomerPage>(CUSTOMERS_ADMIN_URL, { params }).pipe(
      map((raw) => ({
        items: raw?.content ?? [],
        total: raw?.totalElements ?? 0,
        page: (raw?.currentPage ?? 0) + 1,
        pageSize: raw?.pageSize ?? pageSize,
        totalPages: raw?.totalPages ?? 0,
      })),
      catchError((err) => this.fail(err)),
    );
  }

  /** Customer counts by status. */
  stats(): Observable<AdminCustomerStats> {
    return this.http.get<AdminCustomerStats>(`${CUSTOMERS_ADMIN_URL}/stats`).pipe(catchError((err) => this.fail(err)));
  }

  get(id: string): Observable<AdminCustomer> {
    return this.http.get<AdminCustomer>(this.url(id)).pipe(catchError((err) => this.fail(err)));
  }

  block(id: string, body: BlockCustomerBody): Observable<AdminCustomer> {
    return this.http.post<AdminCustomer>(`${this.url(id)}/block`, body).pipe(catchError((err) => this.fail(err)));
  }

  unblock(id: string, body: UnblockCustomerBody): Observable<AdminCustomer> {
    return this.http.post<AdminCustomer>(`${this.url(id)}/unblock`, body).pipe(catchError((err) => this.fail(err)));
  }

  private url(id: string): string {
    return `${CUSTOMERS_ADMIN_URL}/${encodeURIComponent(id)}`;
  }

  private fail(err: unknown): Observable<never> {
    if (err instanceof HttpErrorResponse) {
      return throwError(() => toUnwrappedError(err.status, err.error));
    }
    return throwError(() => err);
  }
}
