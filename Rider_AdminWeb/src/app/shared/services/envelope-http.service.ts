import { HttpClient, HttpErrorResponse, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, from, of, throwError } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import { BlobDownload, EnvelopeKind, PageView, QueryParams, UnwrappedError } from '../models/api-envelopes.models';
import { TOTAL_COUNT_HEADER } from '../constants/service-urls.constants';
import { filenameFromContentDisposition, readBlobText, saveBlob } from '../utils/download.util';
import {
  cleanParams,
  isUnwrappedError,
  pageParamFor,
  toPageView,
  toUnwrappedError,
  unwrapEnvelope,
  wrapRequest,
} from '../utils/envelope.util';

/** Options for write calls. */
export interface WriteOptions {
  /** Train/Config only: wrap the body as `{ requestObject }` (default true). Ignored for Workflow. */
  wrap?: boolean;
}

/**
 * The one HTTP client for Rider_TrainService, Rider_ConfigService and Rider_WorkflowService (they are NOT
 * covered by ApiService, which only understands AdminAPI's `{status, data}`).
 *
 * - Opens the service envelope and returns the payload; `success:false` / `status:false` (answered with 200 or
 *   with an error status) is thrown as an {@link UnwrappedError} -- never `undefined` data.
 * - Wraps Train/Config write bodies as `{ requestObject }`; Workflow bodies stay plain.
 * - `getPage` returns a {@link PageView} (one-based) from any of the three list shapes and sends the right page
 *   base per service.
 * - `getBlob` / `download` fetch files through HttpClient (so the auth interceptor adds the bearer token);
 *   error bodies that arrive as a Blob are parsed into the same {@link UnwrappedError}.
 *
 * Errors carry no translated text: show them with ApiErrorService (`notify(err)` / `messageFor(err)`).
 */
@Injectable({ providedIn: 'root' })
export class EnvelopeHttpService {
  private readonly http = inject(HttpClient);

  get<T>(kind: EnvelopeKind, url: string, params?: QueryParams): Observable<T> {
    return this.http
      .get<unknown>(url, { params: this.params(params), observe: 'response' })
      .pipe(map((res) => this.open<T>(kind, res)), catchError((err) => this.fail(err)));
  }

  /** List call; `page` in `params` is ignored, pass the one-based UI page as `uiPage`. */
  getPage<T>(kind: EnvelopeKind, url: string, uiPage: number, pageSize: number, params?: QueryParams): Observable<PageView<T>> {
    // Workflow names the size param `size`; Train and Config use `pageSize`.
    const sizeParam = kind === 'workflow' ? 'size' : 'pageSize';
    const query: QueryParams = { ...params, page: pageParamFor(kind, uiPage), [sizeParam]: pageSize };
    return this.http.get<unknown>(url, { params: this.params(query), observe: 'response' }).pipe(
      map((res) => {
        const payload = this.open<unknown>(kind, res);
        const header = Number(res.headers.get(TOTAL_COUNT_HEADER));
        return toPageView<T>(kind, payload, Number.isFinite(header) && res.headers.has(TOTAL_COUNT_HEADER) ? header : null);
      }),
      catchError((err) => this.fail(err)),
    );
  }

  post<T, B = unknown>(kind: EnvelopeKind, url: string, body?: B, options: WriteOptions = {}): Observable<T> {
    return this.write<T>('POST', kind, url, body, options);
  }

  put<T, B = unknown>(kind: EnvelopeKind, url: string, body?: B, options: WriteOptions = {}): Observable<T> {
    return this.write<T>('PUT', kind, url, body, options);
  }

  patch<T, B = unknown>(kind: EnvelopeKind, url: string, body?: B, options: WriteOptions = {}): Observable<T> {
    return this.write<T>('PATCH', kind, url, body, options);
  }

  delete<T = void>(kind: EnvelopeKind, url: string, params?: QueryParams): Observable<T> {
    return this.http
      .delete<unknown>(url, { params: this.params(params), observe: 'response' })
      .pipe(map((res) => this.open<T>(kind, res)), catchError((err) => this.fail(err)));
  }

  /** GET a file (CSV, PDF, ...). The service answers the raw file, not an envelope. */
  getBlob(url: string, params?: QueryParams): Observable<BlobDownload> {
    return this.http.get(url, { params: this.params(params), observe: 'response', responseType: 'blob' }).pipe(
      map((res: HttpResponse<Blob>) => ({
        blob: res.body ?? new Blob(),
        filename: filenameFromContentDisposition(res.headers.get('Content-Disposition')),
      })),
      catchError((err) => this.fail(err)),
    );
  }

  /** {@link getBlob} then saves it; emits the filename used. `fallbackName` is used when the server sends none. */
  download(url: string, fallbackName: string, params?: QueryParams): Observable<string> {
    return this.getBlob(url, params).pipe(
      map(({ blob, filename }) => {
        const name = filename ?? fallbackName;
        saveBlob(blob, name);
        return name;
      }),
    );
  }

  private write<T>(method: 'POST' | 'PUT' | 'PATCH', kind: EnvelopeKind, url: string, body: unknown, options: WriteOptions): Observable<T> {
    return this.http
      .request<unknown>(method, url, { body: wrapRequest(kind, body, options.wrap ?? true), observe: 'response' })
      .pipe(map((res) => this.open<T>(kind, res)), catchError((err) => this.fail(err)));
  }

  private open<T>(kind: EnvelopeKind, res: HttpResponse<unknown>): T {
    return unwrapEnvelope<T>(kind, res.body, res.status);
  }

  private params(params?: QueryParams): HttpParams {
    return new HttpParams({ fromObject: cleanParams(params) });
  }

  /** Converts anything thrown in the pipeline to an {@link UnwrappedError} (parsing Blob error bodies). */
  private fail(err: unknown): Observable<never> {
    if (isUnwrappedError(err)) return throwError(() => err);
    if (err instanceof HttpErrorResponse) {
      const body: unknown = err.error;
      if (typeof Blob !== 'undefined' && body instanceof Blob) {
        return from(readBlobText(body)).pipe(
          map((text): unknown => {
            try {
              return JSON.parse(text);
            } catch {
              return text;
            }
          }),
          catchError(() => of<unknown>(null)),
          switchMap((parsed) => throwError(() => toUnwrappedError(err.status, parsed))),
        );
      }
      return throwError(() => toUnwrappedError(err.status, body));
    }
    const message = err instanceof Error ? err.message : '';
    return throwError(() => ({ message, status: 0 }) satisfies UnwrappedError);
  }
}
