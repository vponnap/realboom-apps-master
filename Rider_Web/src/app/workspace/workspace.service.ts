import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';

import { ApiService } from '../shared/services/api-service';
import {
  WORKSPACE_ITEMS_PATH,
  WORKSPACE_MAX_PAGE_SIZE,
  WORKSPACE_PAGE_SIZE,
  WORKSPACE_SUMMARY_PATH,
} from './workspace.constants';
import {
  WorkspaceDraft,
  WorkspaceItem,
  WorkspaceListFilter,
  WorkspacePage,
  WorkspaceStatus,
  WorkspaceSummary,
} from './workspace.models';

/**
 * Notes, to-dos, tasks, record notes and handover notes through the gateway (Rider_ConfigService, /api/v1/config/workspace).
 * The organization and the user are the session's: the server takes them from the token, so nothing here sends them.
 */
@Injectable({ providedIn: 'root' })
export class WorkspaceService {
  private readonly api = inject(ApiService);

  /** One page of the items the user may see, newest first. */
  list(filter: WorkspaceListFilter = {}, page = 0, size = WORKSPACE_PAGE_SIZE): Observable<WorkspacePage> {
    const safeSize = Math.min(Math.max(size, 1), WORKSPACE_MAX_PAGE_SIZE);
    const safePage = Math.max(page, 0);
    return this.api
      .get<Partial<WorkspacePage> | undefined>(`${WORKSPACE_ITEMS_PATH}${this.query(filter, safePage, safeSize)}`)
      .pipe(
        map((res) => ({
          content: res?.content ?? [],
          totalElements: res?.totalElements ?? 0,
          totalPages: res?.totalPages ?? 0,
          size: res?.size ?? safeSize,
          number: res?.number ?? safePage,
        })),
      );
  }

  create(draft: WorkspaceDraft): Observable<WorkspaceItem> {
    return this.api.post<WorkspaceItem>(WORKSPACE_ITEMS_PATH, draft);
  }

  update(id: string, draft: WorkspaceDraft): Observable<WorkspaceItem> {
    return this.api.put<WorkspaceItem>(`${WORKSPACE_ITEMS_PATH}/${encodeURIComponent(id)}`, draft);
  }

  /** Ticks off or re-opens a to-do or task. */
  setStatus(id: string, status: WorkspaceStatus): Observable<WorkspaceItem> {
    return this.api.put<WorkspaceItem>(`${WORKSPACE_ITEMS_PATH}/${encodeURIComponent(id)}/status`, { status });
  }

  remove(id: string): Observable<void> {
    return this.api.delete<void>(`${WORKSPACE_ITEMS_PATH}/${encodeURIComponent(id)}`);
  }

  /** The counters of the Today page. */
  summary(): Observable<WorkspaceSummary> {
    return this.api.get<WorkspaceSummary>(WORKSPACE_SUMMARY_PATH);
  }

  /** The query string of a list request: repeated `kind`, then the other filters, then the paging. */
  private query(filter: WorkspaceListFilter, page: number, size: number): string {
    const params = new URLSearchParams();
    (filter.kinds ?? []).forEach((kind) => params.append('kind', kind));
    if (filter.status) params.set('status', filter.status);
    if (filter.priority) params.set('priority', filter.priority);
    if (filter.scope) params.set('scope', filter.scope);
    if (filter.refType) params.set('refType', filter.refType);
    if (filter.refId) params.set('refId', filter.refId);
    params.set('page', String(page));
    params.set('size', String(size));
    return `?${params.toString()}`;
  }
}
