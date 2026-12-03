import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

/** Query values a call may send; blank and missing ones are left out. */
export type QueryParams = Readonly<Record<string, string | number | boolean | null | undefined>>;

/** Which backend a call goes to: matrimonial-api (the default), Rider_NMS (in-app notifications) or Rider_WalletService (credits). */
export type ApiTarget = 'matrimony' | 'nms' | 'wallet';

/**
 * The one HTTP wrapper for matrimonial-api (`/api/v1/matrimony` below the gateway): feature services call this, never
 * HttpClient directly. The bearer token and correlation id are added by the auth interceptor. matrimonial-api has no
 * success envelope: a 2xx body is the resource itself, and a failure is an HTTP error the caller handles.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly bases: Readonly<Record<ApiTarget, string>> = {
    matrimony: environment.matrimonyApiUrl,
    nms: environment.nmsApiUrl,
    wallet: environment.walletApiUrl,
  };
  private readonly base = this.bases.matrimony;

  get<T>(path: string, params?: QueryParams, target: ApiTarget = 'matrimony'): Observable<T> {
    return this.http.get<T>(`${this.bases[target]}${path}`, { params: this.toParams(params) });
  }

  patch<T>(path: string, body: unknown = {}, target: ApiTarget = 'matrimony'): Observable<T> {
    return this.http.patch<T>(`${this.bases[target]}${path}`, body);
  }

  /** A binary resource (a photo): fetched with the member's token, so it cannot be a plain image link. */
  getBlob(path: string): Observable<Blob> {
    return this.http.get(`${this.base}${path}`, { responseType: 'blob' });
  }

  post<T>(path: string, body: unknown = {}): Observable<T> {
    return this.http.post<T>(`${this.base}${path}`, body);
  }

  put<T>(path: string, body: unknown = {}): Observable<T> {
    return this.http.put<T>(`${this.base}${path}`, body);
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<T>(`${this.base}${path}`);
  }

  private toParams(params?: QueryParams): HttpParams {
    let result = new HttpParams();
    for (const [key, value] of Object.entries(params ?? {})) {
      if (value !== null && value !== undefined && value !== '') {
        result = result.set(key, String(value));
      }
    }
    return result;
  }
}
