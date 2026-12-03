import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, catchError, throwError } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthService } from './auth-service';

/**
 * Single HTTP wrapper for the whole app — every feature injects this
 * directly rather than a per-feature API service. matrimonial-api has no
 * success envelope (a 2xx body IS the resource/array), so this never
 * unwraps a response; each caller handles its own errors in subscribe(error)
 * using ApiErrorEnvelope from models.ts. The one error handled here is a 401:
 * the host's token was refused, so the session is ended (see AuthService.expireSession).
 * The Bearer token itself is attached by the host's HTTP interceptor (or, standalone,
 * by authInterceptorFn).
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly baseUrl = environment.apiUrl;

  constructor(
    private readonly http: HttpClient,
    private readonly auth: AuthService,
  ) {}

  get<T>(path: string, params?: Record<string, unknown>): Observable<T> {
    return this.handleUnauthorized(
      this.http.get<T>(`${this.baseUrl}${path}`, { params: this.buildParams(params) }),
    );
  }

  post<T>(path: string, body?: unknown): Observable<T> {
    return this.handleUnauthorized(this.http.post<T>(`${this.baseUrl}${path}`, body ?? {}));
  }

  put<T>(path: string, body?: unknown): Observable<T> {
    return this.handleUnauthorized(this.http.put<T>(`${this.baseUrl}${path}`, body ?? {}));
  }

  delete<T>(path: string): Observable<T> {
    return this.handleUnauthorized(this.http.delete<T>(`${this.baseUrl}${path}`));
  }

  private handleUnauthorized<T>(request$: Observable<T>): Observable<T> {
    return request$.pipe(
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.auth.expireSession();
        }
        return throwError(() => error);
      }),
    );
  }

  private buildParams(params?: Record<string, unknown>): HttpParams {
    let httpParams = new HttpParams();
    if (!params) return httpParams;
    for (const [key, value] of Object.entries(params)) {
      if (value === undefined || value === null || value === '') continue;
      httpParams = httpParams.set(key, String(value));
    }
    return httpParams;
  }
}
