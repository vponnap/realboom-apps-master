import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '../../environments/environment';
import {
  AUDIT_API_PATH,
  AUDIT_DEFAULT_PAGE_SIZE,
  AUDIT_DEFAULT_RANGE_HOURS,
  AUDIT_EMPTY_FILTER,
  AUDIT_MAX_PAGE_SIZE,
} from './audit-events.constants';
import {
  AuditEnvelope,
  AuditEvent,
  AuditEventType,
  AuditFacets,
  AuditFilter,
  AuditLoadError,
  AuditPage,
  AuditPayload,
  AuditPayloadError,
} from './audit-events.models';
import { auditScopeHeaders } from './audit-events.scope';

/** Error thrown when the backend answers 200 with success=false. */
export class AuditApiError extends Error {
  constructor(message: string, readonly errorCode?: string | null) {
    super(message);
    this.name = 'AuditApiError';
  }
}

/**
 * Data access for Rider_AuditService through the gateway (`{gatewayUrl}/v1/audit/...`).
 * Query building and response mapping live here; components only orchestrate state.
 */
@Injectable({ providedIn: 'root' })
export class AuditEventsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.gatewayUrl}${AUDIT_API_PATH}/events`;

  /** Headers that let an organization-wide caller look across organizations; empty for everyone else. */
  private scopeHeaders(): Record<string, string> {
    return auditScopeHeaders(localStorage.getItem('access_token'));
  }

  /** Filter with the sensible default window (last 24 hours), in datetime-local format. */
  defaultFilter(now: Date = new Date()): AuditFilter {
    const from = new Date(now.getTime() - AUDIT_DEFAULT_RANGE_HOURS * 3_600_000);
    return { ...AUDIT_EMPTY_FILTER, from: this.toLocalInput(from), to: '' };
  }

  /** Date -> `YYYY-MM-DDTHH:mm` in local time (value format of <input type="datetime-local">). */
  toLocalInput(date: Date): string {
    const pad = (n: number): string => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
  }

  /** datetime-local value (local time) -> ISO-8601 instant, or null when empty/invalid. */
  toInstant(value: string): string | null {
    if (!value) return null;
    const d = new Date(value);
    return Number.isNaN(d.getTime()) ? null : d.toISOString();
  }

  /** Query parameters for search/export; empty values are omitted, `size` is clamped to the server cap. */
  buildParams(filter: AuditFilter, eventType?: AuditEventType | null, page?: number, size?: number): HttpParams {
    const values: Record<string, string | null> = {
      eventType: eventType ?? null,
      userId: filter.userId,
      role: filter.role,
      feature: filter.feature,
      screenKey: filter.screenKey,
      outcome: filter.outcome,
      channel: filter.channel,
      method: filter.method,
      path: filter.path,
      correlationId: filter.correlationId,
      from: this.toInstant(filter.from),
      to: this.toInstant(filter.to),
    };
    let params = new HttpParams();
    for (const [key, raw] of Object.entries(values)) {
      const value = raw?.trim();
      if (value) params = params.set(key, value);
    }
    if (page !== undefined) {
      params = params.set('page', String(Math.max(0, Math.floor(page))));
      const clamped = Math.min(AUDIT_MAX_PAGE_SIZE, Math.max(1, Math.floor(size ?? AUDIT_DEFAULT_PAGE_SIZE)));
      params = params.set('size', String(clamped));
    }
    return params;
  }

  search(filter: AuditFilter, eventType: AuditEventType | null, page: number, size: number): Observable<AuditPage<AuditEvent>> {
    return this.http
      .get<AuditEnvelope<AuditPage<AuditEvent>>>(this.base, { params: this.buildParams(filter, eventType, page, size), headers: this.scopeHeaders() })
      .pipe(map((res) => this.normalisePage(this.unwrap(res))));
  }

  getById(id: number): Observable<AuditEvent> {
    return this.http.get<AuditEnvelope<AuditEvent>>(`${this.base}/${id}`, { headers: this.scopeHeaders() }).pipe(map((res) => this.unwrap(res)));
  }

  /** Needs AUDIT_EVENT_PAYLOAD_READ; 403 and 404 are expected answers, see {@link classifyPayloadError}. */
  getPayload(id: number): Observable<AuditPayload> {
    return this.http.get<AuditEnvelope<AuditPayload>>(`${this.base}/${id}/payload`, { headers: this.scopeHeaders() }).pipe(map((res) => this.unwrap(res)));
  }

  /** Every event of one request chain, oldest first. */
  getByCorrelation(correlationId: string): Observable<AuditEvent[]> {
    return this.http
      .get<AuditEnvelope<AuditEvent[]>>(`${this.base}/correlation/${encodeURIComponent(correlationId)}`, { headers: this.scopeHeaders() })
      .pipe(map((res) => this.unwrap(res) ?? []));
  }

  getFacets(): Observable<AuditFacets> {
    return this.http.get<AuditEnvelope<Partial<AuditFacets>>>(`${this.base}/facets`, { headers: this.scopeHeaders() }).pipe(
      map((res) => {
        const f = this.unwrap(res) ?? {};
        return {
          eventTypes: f.eventTypes ?? [],
          roles: f.roles ?? [],
          features: f.features ?? [],
          screenKeys: f.screenKeys ?? [],
          outcomes: f.outcomes ?? [],
          channels: f.channels ?? [],
        };
      }),
    );
  }

  /** CSV of the filtered events; `withPayloads` uses the separately privileged export. */
  exportCsv(filter: AuditFilter, eventType: AuditEventType | null, withPayloads: boolean): Observable<Blob> {
    const url = withPayloads ? `${this.base}/export/payloads` : `${this.base}/export`;
    return this.http.get(url, { params: this.buildParams(filter, eventType), headers: this.scopeHeaders(), responseType: 'blob' });
  }

  /** Maps a failed call to what the UI distinguishes: missing privilege (hide) vs. anything else. */
  classifyError(err: unknown): AuditLoadError {
    return err instanceof HttpErrorResponse && (err.status === 403 || err.status === 401) ? 'forbidden' : 'failed';
  }

  /**
   * Maps a failed payload call: 403/401 = no privilege, 404 = nothing was stored for the event (not an error:
   * capture is off for the path, or the payload expired), anything else is a real failure worth a retry.
   */
  classifyPayloadError(err: unknown): AuditPayloadError {
    if (this.classifyError(err) === 'forbidden') return 'forbidden';
    return err instanceof HttpErrorResponse && err.status === 404 ? 'notFound' : 'failed';
  }

  private unwrap<T>(res: AuditEnvelope<T> | null | undefined): T {
    if (!res || res.success === false) {
      throw new AuditApiError(res?.message ?? 'Request failed', res?.errorCode);
    }
    return res.responseObject as T;
  }

  private normalisePage(page: AuditPage<AuditEvent> | null | undefined): AuditPage<AuditEvent> {
    const content = page?.content ?? [];
    return {
      content,
      totalElements: page?.totalElements ?? content.length,
      totalPages: page?.totalPages ?? 1,
      size: page?.size ?? content.length,
      number: page?.number ?? 0,
      numberOfElements: page?.numberOfElements ?? content.length,
      first: page?.first ?? true,
      last: page?.last ?? true,
      empty: page?.empty ?? content.length === 0,
    };
  }
}
