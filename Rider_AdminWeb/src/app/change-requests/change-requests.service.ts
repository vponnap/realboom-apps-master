import { Injectable, inject } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { PageView, QueryParams, UnwrappedError } from '../shared/models/api-envelopes.models';
import { CHANGE_REQUESTS_URL } from '../shared/constants/service-urls.constants';
import { AuthService } from '../shared/services/auth-service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import {
  ChangeRequestDetailView,
  ChangeRequestListParams,
  ChangeRequestTimeline,
  ChangeRequestView,
} from './change-requests.models';
import { CR_COMMENT_MAX, CR_PERMISSION_REVIEW } from './change-requests.constants';
import { canDecide, canWithdraw, hasText, idsFromToken } from './change-requests.util';

const TOKEN_KEY = 'access_token';

/** Workflow-service change requests (maker-checker). All calls go through the Workflow envelope client. */
@Injectable({ providedIn: 'root' })
export class ChangeRequestsService {
  private readonly api = inject(EnvelopeHttpService);
  private readonly auth = inject(AuthService);

  /** Builds the query string of a list call; blank values are dropped by the HTTP client, false flags here. */
  buildQuery(params: ChangeRequestListParams): QueryParams {
    return {
      status: params.status || undefined,
      subjectType: params.subjectType?.trim() || undefined,
      subjectId: params.subjectId?.trim() || undefined,
      mine: params.mine ? true : undefined,
      pendingForMe: params.pendingForMe ? true : undefined,
    };
  }

  /** `page` is the one-based UI page; the client sends the zero-based page the Workflow service expects. */
  list(page: number, size: number, params: ChangeRequestListParams = {}): Observable<PageView<ChangeRequestView>> {
    return this.api.getPage<ChangeRequestView>('workflow', CHANGE_REQUESTS_URL, page, size, this.buildQuery(params));
  }

  get(id: string): Observable<ChangeRequestDetailView> {
    return this.api.get<ChangeRequestDetailView>('workflow', `${CHANGE_REQUESTS_URL}/${encodeURIComponent(id)}`);
  }

  /** A 404 ("no review instance") is an empty timeline, not an error: emits null. */
  timeline(id: string): Observable<ChangeRequestTimeline | null> {
    return this.api
      .get<ChangeRequestTimeline>('workflow', `${CHANGE_REQUESTS_URL}/${encodeURIComponent(id)}/timeline`)
      .pipe(catchError((err: UnwrappedError) => (err.status === 404 ? of(null) : throwError(() => err))));
  }

  approve(id: string, comment?: string): Observable<ChangeRequestView> {
    const text = comment?.trim();
    return this.api.post<ChangeRequestView, { comment: string }>(
      'workflow',
      `${CHANGE_REQUESTS_URL}/${encodeURIComponent(id)}/approve`,
      text ? { comment: text.slice(0, CR_COMMENT_MAX) } : undefined,
    );
  }

  /** The comment is required (the server answers 400 without); rejected here before any call. */
  reject(id: string, comment: string): Observable<ChangeRequestView> {
    if (!hasText(comment)) {
      return throwError(() => ({ message: '', status: 400, errorCode: 'VALIDATION_ERROR' }) satisfies UnwrappedError);
    }
    return this.api.post<ChangeRequestView, { comment: string }>(
      'workflow',
      `${CHANGE_REQUESTS_URL}/${encodeURIComponent(id)}/reject`,
      { comment: comment.trim().slice(0, CR_COMMENT_MAX) },
    );
  }

  withdraw(id: string): Observable<ChangeRequestView> {
    return this.api.post<ChangeRequestView>('workflow', `${CHANGE_REQUESTS_URL}/${encodeURIComponent(id)}/withdraw`);
  }

  /** Number of requests waiting for the signed-in checker (sidebar badge). */
  pendingCount(): Observable<number> {
    return this.list(1, 1, { pendingForMe: true }).pipe(map((page) => page.total));
  }

  /** Identities of the signed-in user: the AdminWeb user id plus the ids in the bearer token. */
  currentUserIds(): string[] {
    const ids = new Set<string>();
    const id = this.auth.currentUser?.id;
    if (id) ids.add(String(id));
    try {
      idsFromToken(localStorage.getItem(TOKEN_KEY)).forEach((v) => ids.add(v));
    } catch {
      /* storage not available */
    }
    return [...ids];
  }

  canReview(): boolean {
    return this.auth.canAccess(CR_PERMISSION_REVIEW);
  }

  /** May the signed-in user approve or reject this request (four-eyes rule applied)? */
  mayDecide(request: ChangeRequestView): boolean {
    return canDecide(request, this.currentUserIds(), this.canReview());
  }

  mayWithdraw(request: ChangeRequestView): boolean {
    return canWithdraw(request, this.currentUserIds());
  }
}
