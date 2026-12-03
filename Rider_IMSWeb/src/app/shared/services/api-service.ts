import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

/**
 * IMS returns DTOs directly (no {status,data} envelope like AdminAPI/UAM) and reports errors as
 * RFC 9457 ProblemDetail JSON (see GlobalExceptionHandler) -- so unlike AdminWeb's ApiService,
 * there's no response envelope to unwrap. Use ProblemDetail.detail (via HttpErrorResponse.error)
 * for user-facing error messages, e.g. err?.error?.detail.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private base = environment.imsApiUrl;

  constructor(private http: HttpClient) {}

  private buildParams(params?: Record<string, any>): HttpParams {
    let p = new HttpParams();
    if (params) {
      Object.entries(params).forEach(([k, v]) => {
        if (v !== undefined && v !== null && v !== '') {
          p = p.set(k, String(v));
        }
      });
    }
    return p;
  }

  get<T>(path: string, params?: Record<string, any>): Observable<T> {
    return this.http.get<T>(`${this.base}${path}`, { params: this.buildParams(params) });
  }

  post<T>(path: string, body?: any, options?: Record<string, any>): Observable<T> {
    return this.http.post<T>(`${this.base}${path}`, body, options);
  }

  put<T>(path: string, body?: any): Observable<T> {
    return this.http.put<T>(`${this.base}${path}`, body);
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<T>(`${this.base}${path}`);
  }

  /** RFC 4122 v4 UUID for the Idempotency-Key header POST /v1/movements requires. */
  newIdempotencyKey(): string {
    return crypto.randomUUID();
  }
}
