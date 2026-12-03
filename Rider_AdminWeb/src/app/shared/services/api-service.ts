import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';

interface ApiResponse<T> {
  status: boolean;
  data?: T;
  message?: string;
  errorCode?: string;
  timestamp?: string;
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  private base = environment.apiUrl;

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

  private unwrap<T>(response: T | ApiResponse<T>): T {
    if (response && typeof response === 'object' && 'status' in response) {
      const apiResponse = response as ApiResponse<T>;
      if (!apiResponse.status) {
        throw {
          error: {
            detail: apiResponse.message || 'Request failed',
            message: apiResponse.message || 'Request failed',
            errorCode: apiResponse.errorCode,
          },
        };
      }
      return apiResponse.data as T;
    }
    return response as T;
  }

  get<T>(path: string, params?: Record<string, any>): Observable<T> {
    return this.http.get<T | ApiResponse<T>>(`${this.base}${path}`, { params: this.buildParams(params) })
      .pipe(map((response) => this.unwrap<T>(response)));
  }

  post<T>(path: string, body?: any, options?: any): Observable<T> {
    return (this.http.post<T | ApiResponse<T>>(`${this.base}${path}`, body, options) as Observable<T | ApiResponse<T>>)
      .pipe(map((response) => this.unwrap<T>(response)));
  }

  patch<T>(path: string, body?: any): Observable<T> {
    return this.http.patch<T | ApiResponse<T>>(`${this.base}${path}`, body)
      .pipe(map((response) => this.unwrap<T>(response)));
  }

  put<T>(path: string, body?: any): Observable<T> {
    return this.http.put<T | ApiResponse<T>>(`${this.base}${path}`, body)
      .pipe(map((response) => this.unwrap<T>(response)));
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<T | ApiResponse<T>>(`${this.base}${path}`)
      .pipe(map((response) => this.unwrap<T>(response)));
  }

  getBlob(path: string, params?: Record<string, any>): Observable<Blob> {
    return this.http.get(`${this.base}${path}`, {
      params: this.buildParams(params),
      responseType: 'blob',
    });
  }

  postMultipart<T>(path: string, formData: FormData, options?: any): Observable<T> {
    return (this.http.post<T | ApiResponse<T>>(`${this.base}${path}`, formData, options) as Observable<T | ApiResponse<T>>)
      .pipe(map((response) => this.unwrap<T>(response)));
  }
}
